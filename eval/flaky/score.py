"""Scores the flaky-test evaluation (D-074) from what Redtrace really posted. Written before any result was read.

Usage: python -I eval/flaky/score.py <report file that must not exist yet>

Reads (no token): the public GitHub API for redtrace-setb (one call for the run list, one per run for its jobs,
one per run for its check runs, about 40 calls of the 60 an hour allowed) and the live Redtrace pages /job-runs
and /flaky. Rules: eval/flaky/README.md.

- Flagged pairs come from the "Redtrace flaky tests" check runs Redtrace posted on each case's commit.
- Missed webhooks: every ci job of every attempt on GitHub must be in /job-runs; any gap stops the scoring.
- Name rule: package left out, the reported name must start with the expected Class.method; an expected [n]
  must also appear. Surefire puts parameter types between them, e.g. ParamTest.parsesNumbers(String)[3].
"""
import csv
import json
import os
import re
import sys
import urllib.request

REPO = "svikhyatha/redtrace-setb"
GH = "https://api.github.com/repos/" + REPO
RT = "https://redtrace-mml5.onrender.com"
HERE = os.path.dirname(os.path.abspath(__file__))

# Which tests each attempt is designed to fail, from the behavior column of manifest.csv (h1 is random: checked
# against GitHub's outcome instead; n1 and n2 fail outside the tests).
DESIGNED_FAILS = {
    "e1": {1: ["FlakyRetryTest.passesOnSecondAttempt"]},
    "e2": {1: ["FlakyCacheTest.warmsUpOnRetry"]},
    "e3": {1: ["FlakyRetryTest.passesOnSecondAttempt"]},
    "c1": {1: ["CalculatorTest.addsPositiveNumbers"], 2: ["CalculatorTest.addsPositiveNumbers"],
           3: ["CalculatorTest.addsPositiveNumbers"]},
    "c2": {1: ["InventoryLimitTest.rejectsNegativeStock"], 2: ["InventoryLimitTest.rejectsNegativeStock"],
           3: ["InventoryLimitTest.rejectsNegativeStock"]},
    "c3": {1: ["ParserErrorTest.parsesBlankInput"], 2: ["ParserErrorTest.parsesBlankInput"],
           3: ["ParserErrorTest.parsesBlankInput"]},
    "n1": {1: []},
    "n2": {1: []},
    "h2": {1: ["MixedTest.flakyOnFirstAttempt", "MixedTest.alwaysFails"], 2: ["MixedTest.alwaysFails"],
           3: ["MixedTest.alwaysFails"]},
    "h3": {1: ["SequenceTest.failsOnAttemptOne"], 2: ["SequenceTest.failsOnAttemptTwo"]},
    "h4": {1: ["FixedLaterTest.roundsHalfUp"]},
    "h5": {1: ["ParamTest.parsesNumbers[3]", "NestedTest$WhenEmpty.returnsZero"]},
    "h6": {1: ["TimeoutTest.respondsInTime"]},
}
RANDOM = {"h1a", "h1b", "h1c", "h1d", "h1e"}


def get(url):
    req = urllib.request.Request(url, headers={"User-Agent": "redtrace-eval", "Accept": "application/json"})
    with urllib.request.urlopen(req, timeout=60) as res:
        return json.load(res)


def short(name):
    """The name without its package: from the first part that starts with an upper-case letter."""
    parts = name.split(".")
    for i, p in enumerate(parts):
        if p[:1].isupper():
            return ".".join(parts[i:])
    return name


def matches(reported, expected):
    s = short(reported)
    m = re.fullmatch(r"(.+?)(\[\d+\])?", expected)
    base, index = m.group(1), m.group(2)
    if not s.startswith(base):
        return False
    rest = s[len(base):]
    if rest and rest[0] not in "([":
        return False  # a longer method name, not the same test
    return index is None or index in rest


def main():
    out_path = sys.argv[1]
    if os.path.exists(out_path):
        sys.exit("report file exists already: " + out_path)
    cases = list(csv.DictReader(open(os.path.join(HERE, "manifest.csv"), encoding="utf-8")))
    lines = []

    def say(text=""):
        lines.append(text)

    runs = get(GH + "/actions/runs?per_page=100")["workflow_runs"]
    by_branch = {}
    for r in runs:
        if r["name"] == "ci":
            by_branch.setdefault(r["head_branch"], []).append(r)
    job_runs = get(RT + "/job-runs?repo=" + REPO)
    if len(job_runs) >= 100:
        say("WARNING: /job-runs returned 100 rows, older rows may be cut off")
    flaky_page = get(RT + "/flaky?repo=" + REPO)
    recorded = {j["jobId"]: j for j in job_runs}

    missing = []
    results = []  # per case: dict
    for c in cases:
        cid, branch = c["case_id"], c["branch"]
        case_runs = sorted(by_branch.get(branch, []), key=lambda r: r["id"])
        info = {"case": c, "runs": []}
        for r in case_runs:
            jobs = get(GH + f"/actions/runs/{r['id']}/jobs?filter=all&per_page=100")["jobs"]
            attempts = {}
            for j in jobs:
                attempts[j["run_attempt"]] = j["conclusion"]
                if j["id"] not in recorded and j["conclusion"] in ("success", "failure"):
                    missing.append(f"{cid} run {r['id']} attempt {j['run_attempt']} job {j['id']}")
            checks = get(GH + f"/commits/{r['head_sha']}/check-runs?filter=all&per_page=100")["check_runs"]
            flagged = []
            for ch in checks:
                if ch["name"] == "Redtrace flaky tests":
                    flagged += re.findall(r"^- `([^`]+)` failed (\d+) times?, passed on re-run",
                                          ch["output"].get("summary") or "", re.M)
            tests_read = {j["runAttempt"]: j["failedTests"] for j in job_runs
                          if j["runId"] == r["id"] and j["workflowName"] == "ci" and j["conclusion"] == "failure"}
            info["runs"].append({"id": r["id"], "attempts": dict(sorted(attempts.items())), "flagged": flagged,
                                 "tests_read": tests_read})
        results.append(info)

    say("Flaky-test evaluation (D-074), scored by eval/flaky/score.py")
    say("Unit: one (run, test) pair. Counts only. Easy and hard are never pooled.")
    say()
    if missing:
        say("MISSED WEBHOOKS (scoring stopped):")
        for m in missing:
            say("  " + m)
        write(out_path, lines)
        return

    say("Missed webhooks: none (every ci job of every attempt on GitHub is in /job-runs).")
    say()
    say("Per case (attempt outcomes from GitHub; flagged = the Redtrace flaky tests check run):")
    totals = {"easy": dict(tp=0, fp=0, fn=0, truth=0, flagged=0), "hard": dict(tp=0, fp=0, fn=0, truth=0, flagged=0)}
    misses = []
    names_ok = names_all = 0
    no_evidence = []
    for info in results:
        c = info["case"]
        cid, group = c["case_id"], c["group"]
        expected = [t for t in c["expected_flaky"].split(";") if t]
        for run in info["runs"]:
            att = run["attempts"]
            outcome = " ".join(f"{a}:{'pass' if v == 'success' else 'fail'}" for a, v in att.items())
            truth = list(expected)
            if cid in RANDOM:
                if att.get(1) == "success":
                    no_evidence.append(cid)
                    say(f"  {cid} run {run['id']}: {outcome} -> no evidence (passed on attempt 1), not scored")
                    continue
            if cid == "h4":
                truth = []
            flagged = [name for name, _ in run["flagged"]]
            t = totals[group]
            t["truth"] += len(truth)
            t["flagged"] += len(flagged)
            hit = [e for e in truth if any(matches(f, e) for f in flagged)]
            false_flags = [f for f in flagged if not any(matches(f, e) for e in truth)]
            t["tp"] += len(hit)
            t["fp"] += len(false_flags)
            t["fn"] += len(truth) - len(hit)
            for e in truth:
                if e not in hit:
                    misses.append(f"{cid} run {run['id']}: missed {e} ({outcome})")
            for f in false_flags:
                misses.append(f"{cid} run {run['id']}: wrongly flagged {f} ({outcome})")
            say(f"  {cid} run {run['id']}: {outcome}; truth {truth or '-'}; flagged "
                f"{[f'{n} N={k}' for n, k in run['flagged']] or '-'}")
            # failed-test names read per failed attempt
            for a, tests in run["tests_read"].items():
                if cid in RANDOM:
                    want = ["RandomTest.coinFlip"]
                else:
                    want = DESIGNED_FAILS.get(cid, {}).get(a)
                    if want is None:
                        continue
                tests = tests or []
                ok = all(any(matches(r, w) for r in tests) for w in want) and len(tests) == len(want)
                names_all += 1
                names_ok += ok
                if not ok:
                    misses.append(f"{cid} run {run['id']} attempt {a}: test names read {tests}, designed {want}")

    for group in ("easy", "hard"):
        t = totals[group]
        say()
        say(f"{group.upper()}: true flaky pairs {t['truth']}, flagged pairs {t['flagged']}")
        say(f"  precision: {t['tp']} of {t['flagged']} flagged pairs are true flaky pairs")
        say(f"  recall: {t['tp']} of {t['truth']} true flaky pairs were flagged")
    say()
    say(f"No evidence (random runs that passed on attempt 1, not scored): {no_evidence or 'none'}")
    say(f"Failed-test names read correctly: {names_ok} of {names_all} failed attempts")
    say()
    say("N on the /flaky page (expected_n summed over runs; random runs: failed attempts before the pass):")
    page = {short(f["test"]): f for f in flaky_page["flaky"]}
    expected_n = {}
    for info in results:
        c = info["case"]
        if c["case_id"] in RANDOM:
            for run in info["runs"]:
                att = run["attempts"]
                passes = [a for a, v in att.items() if v == "success"]
                if passes and att.get(1) != "success":
                    n = sum(1 for a, v in att.items() if v == "failure" and a < max(passes))
                    expected_n["RandomTest.coinFlip"] = expected_n.get("RandomTest.coinFlip", 0) + n
            continue
        if c["case_id"] in ("h2", "h4"):
            continue  # h2's flaky test is an expected miss; h4 is not flaky
        for t, n in zip([x for x in c["expected_flaky"].split(";") if x], c["expected_n"].split(";")):
            expected_n[t] = expected_n.get(t, 0) + int(n)
    for t, n in sorted(expected_n.items()):
        shown = [f for k, f in page.items() if matches(k, t)]
        got = shown[0]["failedThenPassed"] if shown else 0
        mark = "ok" if got == n else "DIFFERENT"
        say(f"  {t}: expected {n}, page shows {got} ({mark})")
        if got != n:
            misses.append(f"N for {t}: expected {n}, page shows {got}")
    say()
    say("Consistent failures on the /flaky page (expected: c1, c2, c3 and h2's always-failing test):")
    for f in flaky_page["consistent"]:
        say(f"  {short(f['test'])}: failed every attempt ({f['failedAttempts']} attempts, {f['runs']} runs)")
    for c in results:
        for e in [x for x in c["case"]["expected_consistent"].split(";") if x]:
            if not any(matches(f["test"], e) for f in flaky_page["consistent"]):
                misses.append(f"consistent failure {e} not shown")
    say()
    say("Every miss and mistake:")
    for m in misses or ["none"]:
        say("  " + m)
    write(out_path, lines)


def write(path, lines):
    with open(path, "x", encoding="utf-8") as f:
        f.write("\n".join(lines) + "\n")
    print("\n".join(lines))


if __name__ == "__main__":
    main()
