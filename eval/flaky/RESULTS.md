# Flaky-test evaluation: results (D-074, D-075)

Run once on 2026-12-24, on svikhyatha/redtrace-setb, against the live Redtrace. Full report: `flaky-run1.txt` in the private data folder. Counts only; easy and hard cases are never pooled.

Order: the expected answers and scoring rules (manifest.csv, README.md) were committed at 15:01 UTC and the test files (faults/) at 16:26 UTC, both before any case was pushed. The scoring script (score.py) was committed at 16:40 UTC, after the last case run had finished (16:35 UTC) and before any result was read.

## Result

| Group | True flaky pairs | Flagged pairs | Precision | Recall |
|---|---|---|---|---|
| Easy (8 cases) | 3 | 3 | 3 of 3 | 3 of 3 |
| Hard (10 cases) | 8 | 7 | 7 of 7 | 7 of 8 |

One unit is one (run, test) pair. Flagged pairs are read from the "Redtrace flaky tests" check runs Redtrace posted on each case's commit.

Also checked:
- Missed webhooks: none. Every `ci` job of every attempt on GitHub was in Redtrace's `/job-runs` before scoring.
- Failed-test names read correctly: 24 of 24 failed attempts, including a parameterized invocation (`ParamTest.parsesNumbers(String)[3]`), a nested class (`NestedTest$WhenEmpty.returnsZero`) and a timeout.
- "Failed N times" on the `/flaky` page: 8 of 8 tests show the expected N (e1 and e3 together give 2).
- Consistent failures: all 4 expected tests are listed separately (c1, c2, c3 and h2's always-failing test), each failed all 3 attempts.
- No false flags: 0 on the 3 consistent failures, the 2 non-test failures (curl and config errors that passed on re-run) and the failure fixed by a new commit (h4).

## Correction (2026-12-24): the name rule

README.md says a reported name is correct when it "ends with" the expected `Class.method`. That rule did not allow for Surefire printing parameter types between the method and the invocation index: the parameterized test is reported as `ParamTest.parsesNumbers(String)[3]`, which does not end with `ParamTest.parsesNumbers`. score.py used a looser match (the name starts with `Class.method`, followed only by parameters and the expected index). The original rule in README.md is left as written.

On a strict reading of the written rule, the h5 parameterized pair counts as both a false flag and a miss:

| Group | Precision | Recall |
|---|---|---|
| Hard, loose match (score.py) | 7 of 7 | 7 of 8 |
| Hard, strict reading of README.md | 6 of 7 | 6 of 8 |

Easy cases are the same either way. On the strict reading, test names read correctly would also be 23 of 24 failed attempts, and the page would show 7 of 8 tests with the expected N.

## Every miss

- h2: `MixedTest.flakyOnFirstAttempt` was not flagged. It failed on attempt 1 and then passed, but its neighbour `MixedTest.alwaysFails` failed every attempt, so the job never passed. The rule needs a passing attempt, so this was listed as an expected miss before the run.

## Random test (h1a to h1e)

`RandomTest.coinFlip` failed with chance 0.5 on each attempt, in exactly 5 runs:

| Run | Attempts | Scored |
|---|---|---|
| h1a | pass | no evidence, not scored |
| h1b | fail, pass | flagged, N=1 |
| h1c | pass | no evidence, not scored |
| h1d | pass | no evidence, not scored |
| h1e | fail, pass | flagged, N=1 |

Only 2 of the 5 random runs gave evidence. No run failed all 3 attempts, so the case where a flaky test is missed because it never passes did not come up here (h2 covers it by design). All other flaky cases were scripted to fail on a chosen attempt.

## Limits

- The flakiness is simulated: all cases but the random one are scripted to fail on a chosen attempt number, and the random one gave evidence in only 2 of 5 runs. Real flaky tests fail for timing, order or shared-state reasons.
- One person wrote the cases, the rule and the scorer, knowing the rule.
- The set is small: 11 true flaky pairs, 18 cases, one repository and one build tool (Maven Surefire).
- A flaky test that nobody re-runs is never found, and one in a job that never passes is missed (h2).
- Re-runs were started by a helper workflow in the test repository, not by people, and always re-ran only the failed jobs.
