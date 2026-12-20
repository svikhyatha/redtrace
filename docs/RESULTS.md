# RESULTS

Results are recorded here, not in EVALUATION.md (frozen). Counts only. No accuracy figure is claimed from Set A (see EVALUATION.md, top).

## Run 1: baselines B0, B1, B2 on Set A

- Date: 2026-12-17
- Code: commit f8a8b0d (analyzer module, EvalMain)
- B2 keyword file: eval/baselines/b2-keywords.txt, frozen at tag baseline-frozen (commit 4075ebd), unchanged
- Set A: 11 jobs from 9 runs. Evidence-hit n = 10 jobs from 8 runs (the UNKNOWN job has no gold phrase)
- Full console output (with log excerpts, third-party text) is kept outside git: redtrace-data/run1-baselines.txt

How to reproduce: build with `.\mvnw.cmd -B -pl analyzer test`, then run
`java -cp analyzer\target\classes io.github.svikhyatha.redtrace.analyzer.eval.EvalMain eval\set-a <fixtures dir> eval\baselines\b2-keywords.txt`
The loader checks every log file against the sha256, size and gold phrase counts in eval/set-a, so a wrong or changed file stops the run.

### Counts

| System | Class correct | Evidence hit | Mean excerpt length |
|---|---|---|---|
| B0 (always UNKNOWN) | 1 of 11 jobs, 1 of 9 runs | not scored | 0 lines |
| B1 (first [ERROR] line) | not scored | 2 of 10 jobs, 1 of 8 runs | 0.80 lines |
| B2 (frozen keywords, fixed order) | 11 of 11 jobs, 9 of 9 runs | 9 of 10 jobs, 7 of 8 runs | 1.00 lines |

B2 right for the right reason: 9 jobs, 7 runs. B2 class correct but evidence miss (accidental): 1 job, 1 run (zookeeper 49492661000: B2 returned the first FAILURE! line of 6 matching lines, not the line naming the failing test). B2 class wrong: 0 jobs.

### Per job

| Run | Job | Gold | B0 class | B1 evidence | B2 class | B2 evidence |
|---|---|---|---|---|---|---|
| 49295059980 | mvn (jdk25, ...) | STATIC_ANALYSIS | UNKNOWN | hit | STATIC_ANALYSIS | hit |
| 49295059980 | mvn (qa-checks, ...) | STATIC_ANALYSIS | UNKNOWN | hit | STATIC_ANALYSIS | hit |
| 48929770237 | Test JDK 17 | INFRA_NETWORK | UNKNOWN | miss (no [ERROR] line) | INFRA_NETWORK | hit |
| 48930111576 | Test JDK 17 | INFRA_NETWORK | UNKNOWN | miss (no [ERROR] line) | INFRA_NETWORK | hit |
| 48930921479 | Test JDK 17 | STATIC_ANALYSIS | UNKNOWN | miss | STATIC_ANALYSIS | hit |
| 48930921479 | Test JDK 8 | STATIC_ANALYSIS | UNKNOWN | miss | STATIC_ANALYSIS | hit |
| 48840847525 | website-site | INFRA_NETWORK | UNKNOWN | miss | INFRA_NETWORK | hit |
| 48849219676 | website-site | INFRA_NETWORK | UNKNOWN | miss | INFRA_NETWORK | hit |
| 48842277292 | website-site | INFRA_NETWORK | UNKNOWN | miss | INFRA_NETWORK | hit |
| 48844749535 | Istio Ambient ALS | UNKNOWN | UNKNOWN | not scored | UNKNOWN | not scored |
| 49492661000 | mvn (full-build-java-tests, ...) | CODE_REGRESSION | UNKNOWN | miss | CODE_REGRESSION | miss |

### Limits (read before quoting any number)

- Set A is a development set. B2 is not blind: its authors had read these logs, and keywords such as the HTTP 429 and ETIMEDOUT phrases came from them. These numbers say B2 is a strong ceiling on this data. They do not say B2 generalizes.
- n is tiny: 11 jobs, 9 runs, 5 distinct causes plus 1 UNKNOWN. Jobs in one run share a cause.
- DEPENDENCY_RESOLUTION and CONFIG_WORKFLOW have no real examples. B2 is untested on them.
- The 120-order priority robustness is empty on Set A: no job matched more than one class (the UNKNOWN job matched none), so all 11 jobs are correct in 120 of 120 orders. It says nothing about priority yet.
- B2 already gets every Set A class right, so Set A cannot show that the analyzer beats B2 on class. On evidence the possible gain is at most 1 job. See D-047.
- B1 is evidence only. On the three website-site jobs its first [ERROR] line is an unrelated Maven POM message, not the timeout.

## Run 2: fingerprint grouping check on Set A

- Date: 2026-12-17
- Code: commit 4865004 (Normalizer, Fingerprint, GroupingCheck)
- Input: the 1-line excerpts of B2, because the analyzer does not exist yet. So this checks the fingerprint on a stand-in for real evidence lines.
- Cause proxy: repo plus gold phrase. It gives the 5 distinct causes of EVALUATION.md. The UNKNOWN job has no phrase and is excluded.
- Console output kept outside git: redtrace-data/run2-baselines.txt. The B0, B1 and B2 sections are identical to run 1 (compared line by line, 0 lines changed).

### Counts

- Scored jobs with a fingerprint: 10 of 10, in 5 groups
- Same-cause pairs: 6, false splits: 0
- Different-cause pairs: 39, false merges: 0
- Groups: accumulo checkstyle (2 jobs, 1 run), druid 429 (2 jobs, 2 runs), druid checkstyle (2 jobs, 1 run), zookeeper website-site ETIMEDOUT (3 jobs, 3 runs), zookeeper test (1 job)
- ROADMAP check passed: the 3 zookeeper website-site runs share one fingerprint and distinct Set A failures do not

### Limits (read before quoting)

- Set A is a development set. These are counts, not accuracy, and not a held-out result.
- Most of the 39 different-cause pairs are easy because the failures are of different classes. The informative ones are few, for example accumulo vs druid Checkstyle (same phrase, different projects), which stayed apart.
- The ETIMEDOUT group matched because the three excerpts are the same line with nothing volatile in it. So this check barely exercises the normalizer. It says nothing about timestamps or ids inside real evidence lines, and nothing about the same failure splitting across commits through line numbers. Set A has no such pair.
- That excerpt is a generic one-line message. Two different hosts timing out with the same line would merge. The analyzer's richer evidence is expected to separate them. This is to be tested on Set B.

## Run 3: analyzer v0 (A0) on Set A

- Date: 2026-12-18
- Code: commit 4ec640f (A0 draft rules, frozen at that commit, not tuned on Set A)
- Console output kept outside git: redtrace-data/run3-baselines.txt. The B0, B1, B2 and run 2 fingerprint sections are identical to run 2 (compared line by line, 0 lines changed).

### Counts (A0 vs B2, same Set A)

| | B2 | A0 |
|---|---|---|
| Class correct | 11 of 11 jobs, 9 of 9 runs | 11 of 11 jobs, 9 of 9 runs |
| Evidence hit | 9 of 10 jobs, 7 of 8 runs | 10 of 10 jobs, 8 of 8 runs |
| Right for the right reason | 9 jobs, 7 runs | 10 jobs, 8 runs |
| Accidental (class right, evidence miss) | 1 job, 1 run | 0 jobs, 0 runs |
| Mean excerpt length | 1.00 lines | 1.80 lines |
| Fingerprint groups | 5 (6 same-cause pairs, 0 false splits; 39 different-cause pairs, 0 false merges) | 5 (same counts, same groups) |

### Limits (read before quoting)

- Set A is a development set. These are counts, not accuracy, and not a held-out result.
- The class result is a tie with B2. Set A cannot separate them (see D-047).
- The whole evidence gain is 1 job: zookeeper 49492661000. The A0 CODE_REGRESSION summary-line rule was written because B2 missed that job, so this gain is not a fair test of the rule.
- A0 excerpts are longer than B2's (1.80 vs 1.00 lines on average). Longer excerpts have more chance to contain the gold phrase. The cap is 10 lines for A0 and 1 line for B2, so the comparison favors A0 by design.
- The grouping result is identical to B2's. It does not show that A0's richer evidence is better for grouping.
- DEPENDENCY_RESOLUTION and CONFIG_WORKFLOW still have no real examples. A0's rules for them are untested.
- A0 matched 4 classes, each with a true example. Whether it holds up on logs written by other people is open until Set B.

## Run 4: Set B dev split (B0, B1, B2, A0)

- Date: 2026-12-20
- Code: commit 9b2ef07 (SetBLoader, SetBMain). A0 rules are unchanged from commit 4ec640f, so A0 was not tuned on Set B.
- Data: eval/set-b/manifest.csv (split fixed in commit b9f079d before any log existed; gold phrases for k01 and k20 edited in commit f783e7f, see disclosures). 15 dev jobs, 15 runs, 5 classes with 3 jobs each, 10 distinct injected faults. Held-out jobs were not opened by this run and the code refuses to score them.
- Console output kept outside git: redtrace-data/run4-setb-dev.txt.

### Counts

| | B0 | B1 | B2 | A0 |
|---|---|---|---|---|
| Class correct | 0 of 15 jobs | n/a | 9 of 15 jobs, 9 of 15 runs | 9 of 15 jobs, 9 of 15 runs |
| Evidence hit | n/a | 5 of 15 jobs | 0 of 15 jobs | 8 of 15 jobs, 8 of 15 runs |
| Class right, evidence hit | n/a | n/a | 0 | 5 |
| Class right, evidence miss | n/a | n/a | 9 | 4 |
| Class wrong, evidence hit | n/a | n/a | 0 | 3 |
| Class wrong, evidence miss | n/a | n/a | 6 | 3 |
| Mean excerpt length (lines) | 0 | 0.73 | 0.60 | 3.07 |
| Jobs with a fingerprint | n/a | n/a | 9 of 15 | 15 of 15 |
| Fingerprint groups | n/a | n/a | 4 | 9 |
| Same-cause pairs, false splits | n/a | n/a | 3, 0 | 5, 0 |
| Different-cause pairs, false merges | n/a | n/a | 33, 4 | 100, 2 |

Per class, B2 and A0 are identical: CODE_REGRESSION 3 of 3 jobs (3 of 3 runs), STATIC_ANALYSIS 3 of 3, DEPENDENCY_RESOLUTION 3 of 3, INFRA_NETWORK 0 of 3, CONFIG_WORKFLOW 0 of 3. The six misses are all UNKNOWN predictions. No job matched two classes, so the 120-order B2 priority robustness is empty again (9 correct in all orders, 6 in no order, 0 in some).

### What the fingerprint counts mean

- A0 grouped all 5 same-cause repeat pairs (0 false splits).
- A0's 2 false merges are the unused-import fault and the braces fault. Their evidence shows only the checkstyle plugin line, which does not name the violated rule. B2 has the same 2 merges plus 2 more (nonexistent artifact vs nonexistent test library version, same generic dependency line).
- B2 and A0 pair counts are not comparable: B2 only fingerprints the 9 jobs where it names a class and gives a line, A0 fingerprints all 15.

### Limits (read before quoting)

- Dev split of a controlled set: 15 jobs, 10 distinct faults. One person wrote both the faults and the rules. This is not real-world accuracy and not a held-out result.
- The class result is a tie. Both systems get 0 of 3 on INFRA_NETWORK and CONFIG_WORKFLOW because the Set B messages there (curl failures, an HTTP 503 from curl, a misspelled Maven phase, a missing working directory) match no keyword. That says the keyword lists are narrow, not that those classes are hard.
- The evidence gap (A0 8 of 15, B2 0 of 15) mixes two effects. B2 returns one line, here usually a summary line such as the test-class result or the plugin goal, not the cause line. A0 returns up to 10 lines (3.07 on average). B2 at equal length was not measured.
- 3 of A0's 8 evidence hits are in jobs where its class is wrong: the UNKNOWN fallback shows the last lines before the failing step, and the cause line was among them.
- A0 scored 10 of 10 on Set A evidence but 8 of 15 here. A0 was shaped partly by Set A, so this is the more honest number, but it is still a development split.

### Disclosures about the held-out split

- gold phrases for k01 and k20 (same fault) were edited after the author read their cause line: Maven prints java.lang.String, not String. Only that line (and the 6 or fewer error-like lines printed with it) was read.
- k02 and k03 were first pushed without their fault because of a timestamp bug in inject.ps1 (same size and same timestamp as the baseline file, so git skipped them). Their first runs were green. The author read the first and last lines of those green logs to diagnose it. The branches were deleted and re-pushed with the fix (commit f783e7f), and the new failing logs were used.
- No other held-out log was read. The collect script checks phrase presence only (all 30 phrases occur in 1 to 5 lines).

### What follows

A0 stays recorded as it is at commit 4ec640f. Rule changes from here are allowed against the dev split only, as a new version A1, each change logged with the dev miss that motivated it. The held-out split is run once, at M5, with frozen rules.

## Run 5: A1 on Set B dev and on Set A (2026-12-20)

Code: commit e9138d6 (A1 = AnalyzerV1 and ClassRulesV1; A0 unchanged). Set B dev: `SetBMain ... dev`, output kept outside git in `run5-setb-dev.txt`. Set A: `EvalMain`, output in `run5-seta.txt`. Counts only. B0, B1 and B2 lines are unchanged from Runs 1 and 4 and are not repeated.

**Set B dev (15 jobs, 15 runs, 10 faults).** A1 rules were written after reading the A0 misses on these same jobs (D-049), so this split is no longer blind to A1.

| | A0 (Run 4) | A1 |
|---|---|---|
| class correct, jobs | 9 of 15 | 15 of 15 |
| evidence hit, jobs | 8 of 15 | 15 of 15 |
| class correct and evidence hit | 5 | 15 |
| mean excerpt length | 3.07 lines | 1.73 lines |
| fingerprint groups | 9 | 10 |
| same-cause pairs / false splits | 5 / 0 | 5 / 0 |
| different-cause pairs / false merges | 100 / 2 | 100 / 0 |

**Set A (11 jobs, 9 runs), regression check only.** A1: class correct 11 of 11 jobs and 9 of 9 runs; evidence hit 10 of 10 jobs and 8 of 8 runs; mean excerpt 1.80 lines; 5 fingerprint groups; same-cause pairs 6, false splits 0; different-cause pairs 39, false merges 0. These are the same counts as A0 in Run 3. No regression on Set A.

**What this does not show.**
- 15 of 15 on Set B dev is a fit, not a result. Each A1 change was written against a dev miss, so a perfect dev score is what fitting looks like. It says nothing about unseen logs.
- B2 was not given the same dev-informed edits, so A1 against B2 on this split is not a fair comparison.
- Set A was already a development set for A0; its unchanged counts only show A1 did not break it.
- The false merge that disappeared (lint-unused vs lint-braces) disappeared because A1 now shows the Checkstyle violation line. That is a fix for one known cause, not proof of a general grouping property.
- Several A1 patterns are single-case rules (for example "with working directory", k29). They may never fire on other logs.

**Disclosures.** No held-out log was read for this run. The held-out faults were written by the same author as the rules, so held-out is "not used for tuning", not "unseen by the author" (D-049). The held-out-informed patterns "Could not resolve host" and "Operation timed out" were deliberately not added.

**What follows.** Further rule edits against these 15 dev jobs would only fit them more, so rule work on dev stops here. A1 is the candidate for the M5 freeze. The held-out split is run once, at M5, with the rules frozen at their commit. Any later rule change is reported separately and never as a held-out result. Next work is the backend skeleton (M3).

## Run 6: A1 with the second Checkstyle format (2026-12-20)

Code: the commit that adds D-061 (one new pattern in ClassRulesV1). Same commands as Run 5, outputs kept outside git in `run6-seta.txt` and `run6-setb-dev.txt`. B0, B1, B2 and A0 are unchanged.

- Set B dev (15 jobs): the report is identical to Run 5.
- Set A (11 jobs, 9 runs): class correct 11 of 11 jobs, evidence hit 10 of 10 scored jobs, fingerprint groups 5, false splits 0, false merges 0. These counts are the same as in Run 5. For 2 jobs of 1 run the excerpt now also contains the line that names the file and the rule, and the mean excerpt length went from 1.80 to 2.00 lines.

Limits: both are development sets, so this shows only that the change broke nothing there. The change did not come from a miss in these counts (D-061).

## Run 7: Set B held-out, run once with frozen rules (2026-12-21)

Code: commit 5ea57a4, rules A1 frozen at 4e55e4b (D-062, pushed before the run). Data: the 15 held-out jobs, 15 runs, 10 injected faults, 5 classes with 3 jobs each. Full report kept outside git in `run7-setb-heldout.txt`, sha256 `b45f86d27925680143890db7bbb81a6d664aca52a15254bdbcb248a6c8507cc4`. Set B is a controlled set, so this says nothing about CI failures in general.

A fault counts only when all its jobs are right.

| System | Class correct: jobs | faults | Evidence hit: jobs | faults | Mean excerpt lines |
|---|---|---|---|---|---|
| B0 always UNKNOWN | 0 of 15 | 0 of 10 | - | - | - |
| B1 first [ERROR] line | - | - | 4 of 15 | 3 of 10 | 0.60 |
| B2 keywords | 9 of 15 | 6 of 10 | 0 of 15 | 0 of 10 | 0.60 |
| A0 | 9 of 15 | 6 of 10 | 7 of 15 | 4 of 10 | 3.13 |
| A1 | 10 of 15 | 7 of 10 | 11 of 15 | 7 of 10 | 3.07 |

A1 by class (rows: gold, columns: predicted):

| | CODE_REGRESSION | STATIC_ANALYSIS | DEPENDENCY_RESOLUTION | INFRA_NETWORK | CONFIG_WORKFLOW | UNKNOWN |
|---|---|---|---|---|---|---|
| CODE_REGRESSION | 3 | 0 | 0 | 0 | 0 | 0 |
| STATIC_ANALYSIS | 0 | 3 | 0 | 0 | 0 | 0 |
| DEPENDENCY_RESOLUTION | 0 | 0 | 3 | 0 | 0 | 0 |
| INFRA_NETWORK | 0 | 0 | 0 | 0 | 0 | 3 |
| CONFIG_WORKFLOW | 0 | 0 | 0 | 0 | 1 | 2 |

Class and evidence both right: A1 8 of 15 jobs, A0 4, B2 0. No system gave a wrong class other than UNKNOWN.

Grouping by fingerprint: A1 false merges 0 of 100 different-cause pairs, false splits 2 of 5 same-cause pairs (A0: 2 and 2).

### What this shows
- Class: A1 beats B2 by 1 job (10 against 9), which is 1 fault. That is too small to claim that A1 classifies better than a keyword list.
- Evidence: A1 beats B2 by 11 jobs against 0. Part of this comes from length: A1 may return 5 lines and B2 returns 1. In 3 of the 11 hits A1 answered UNKNOWN, and the right line was only among the last lines it shows in that case.
- A1 recognized none of the 3 network failures.

### Every case A1 got wrong
| Case | Fault | Class | Evidence |
|---|---|---|---|
| k10, k14 | server accepts but never answers | INFRA_NETWORK -> UNKNOWN | hit |
| k24 | host does not resolve | INFRA_NETWORK -> UNKNOWN | hit |
| k03, k12 | impossible Java version | CONFIG_WORKFLOW -> UNKNOWN | miss |
| k02 | typo in a method name | right | miss |
| k16 | nonexistent plugin version | right | miss |

The two false splits are the pairs k10, k14 and k03, k12: the same fault got two fingerprints because the fallback lines differ between runs.

The network misses were expected: "Could not resolve host" and "Operation timed out" were left out of A1 on purpose because the held-out split was known to contain such faults (D-049).

### Disclosures
- The same person wrote the faults and the rules. The split was not used for tuning, but it was not unknown to the author.
- D-061 added a second Checkstyle format less than an hour before this run, outside the dev-only rule.
- The gold phrases of k01 and k20 were edited in commit f783e7f before any scoring, and the first pushes of k02 and k03 went wrong and were repeated (see Run 4).
- Two held-out rows of the public manifest (k01, k02) were on screen on 2026-12-20, before the freeze. No rule was changed because of them.
- Any later rule change is a new version and is not a held-out result.

## Run 8: A2 on all of Set B (2026-12-21)

A2 rules: D-064, commit 17b9179. All 30 Set B jobs are development data for A2, and its rules were written from the misses of Run 7. So this is a fit, not a result: class correct 30 of 30, evidence hit 30 of 30, false splits 1 of 10 same-cause pairs (k10, k14: the millisecond count in curl's timeout message), false merges 0 of 425 different-cause pairs. Report outside git in `run8-a2-setb-all.txt`.

On the 11 Set A jobs A2 gives the same class, evidence and fingerprint as A1 (checked by counting differences: 0).

## Run 9: Set C held-out, run once with frozen A2 rules (2026-12-21)

Code: commit 066ab79, rules A2 frozen at 17b9179 (freeze pushed in 77efbcc before any Set C log was downloaded). Data: 10 new injected faults, one job each (D-063): 4 INFRA_NETWORK, 4 CONFIG_WORKFLOW, 1 CODE_REGRESSION, 1 DEPENDENCY_RESOLUTION. Full report kept outside git in `run9-setc-heldout.txt`, sha256 `e76258ad803472a10d64efe74e797d835bacf642e10b7a641c7528254e385a85`. Set C was made mostly from the two classes where A1 was weak, so its counts cannot be compared with Set B and are never added to it.

| System | Class correct | Evidence hit | Both right | Mean excerpt lines |
|---|---|---|---|---|
| B0 always UNKNOWN | 0 of 10 | - | - | - |
| B1 first [ERROR] line | - | 0 of 10 | - | 0.30 |
| B2 keywords | 1 of 10 | 2 of 10 | 1 | 0.20 |
| A0 | 1 of 10 | 8 of 10 | 1 | 4.30 |
| A1 | 1 of 10 | 8 of 10 | 1 | 4.30 |
| A2 | 5 of 10 | 9 of 10 | 5 | 2.70 |

A2 by class: INFRA_NETWORK 3 of 4, CONFIG_WORKFLOW 1 of 4, CODE_REGRESSION 0 of 1, DEPENDENCY_RESOLUTION 1 of 1. False merges 0 of 45. There are no repeated faults, so nothing is known about false splits here.

### What this shows
- Class: A2 is right on 4 jobs more than A1 (5 against 1), and lost none that A1 had right.
- The 4 gained jobs are exactly the 4 that D-064 named before the run as probably covered. No fault was recognized that the author had not expected, so this confirms that the new rules work as designed on new logs. It does not show that they cover wordings nobody thought of.
- Evidence: A2 gains 1 job on A1 (9 against 8). 3 of the 9 hits have the class UNKNOWN, so the right line was only among the last lines shown. A1 and A0 have 6 such hits of 8.

### Every case A2 got wrong
| Case | Fault | Class | Evidence |
|---|---|---|---|
| k34 | Maven repository host does not resolve | INFRA_NETWORK -> UNKNOWN | miss |
| k36 | secret is not set | CONFIG_WORKFLOW -> UNKNOWN | hit |
| k37 | workflow names a missing POM file | CONFIG_WORKFLOW -> UNKNOWN | hit |
| k38 | workflow calls a missing Maven wrapper | CONFIG_WORKFLOW -> UNKNOWN | hit |
| k39 | wrong text for HTTP status 504 (test fails) | CODE_REGRESSION -> INFRA_NETWORK | hit |

k39 is the first wrong class other than UNKNOWN on a held-out set. The failed assertion contains "503 Service Unavailable", and INFRA_NETWORK comes before CODE_REGRESSION in the fixed order. A0, A1 and B2 make the same mistake.

### Disclosures
- The same person wrote the faults and the rules and knew the faults when writing the rules (D-063, D-064). This is weaker than unseen data.
- The run status and the failed step name of each Set C run were read before the A2 rules were written. No log was downloaded or read until the freeze was pushed.
- 9 of the 10 faults had been tried on the author's PC before, with only the number of matching lines printed.
- Set C is now used. Any later rule change needs a new held-out set.
