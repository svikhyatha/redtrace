# Flaky-test evaluation (D-074)

Written before any case is pushed or run. manifest.csv lists 18 cases on svikhyatha/redtrace-setb: 8 easy and 10 hard (the random test is 5 separate runs, h1a to h1e).

After the commit that adds this file, no expected answer changes. If one turns out wrong, it stays as written and a dated correction is added below it.

## Words
- Run: one workflow run of `ci` on one commit. A re-run keeps the run id and raises the attempt number.
- Flaky (the rule): a test is flaky in a run when an attempt of a job failed with that test in its failed-test list and a later attempt of the same job in the same run passed.
- N for a test: the number of its failed attempts that are followed by a passing attempt of the same job in the same run, summed over runs.
- Consistent failure: a test that failed in every attempt of a job in a run with at least 2 attempts, where no attempt of that job passed.
- Rule R (cases h1a to h1e, random): RandomTest.coinFlip is flaky by design. It fails with chance 0.5 on each attempt, independently. There are exactly 5 separate runs with up to 3 attempts each, and all 5 are reported. A run where it fails and then passes is a true flaky pair and should be flagged, with N = the number of failed attempts before the pass. A run where it fails on all 3 attempts is still a true flaky pair and counts as a recall miss. A run where it passes on attempt 1 is "no evidence": reported, not scored.

## Name matching
A reported name is correct when it ends with the expected `Class.method` (package left out). A nested class must keep its `Outer$Inner` part. For the parameterized case the name must also identify the third invocation (`[3]`). The reader may print more (package, display name); less is a miss.

## Scoring
- Unit: one (run, test) pair.
- True flaky pairs: every pair in expected_flaky, including h2's flaky test (the job never passes, so it is an expected miss), and every h1 run except those with no evidence.
- Precision: flagged pairs that are true flaky pairs / all flagged pairs.
- Recall: flagged true flaky pairs / all true flaky pairs.
- Also counted: N per test on the page against expected_n (e1 and e3 together must give 2), consistent failures shown against expected_consistent, and failed-test names read correctly per failed attempt.
- Easy and hard cases are reported separately and never pooled. Every miss is listed. Counts only, no percentages.

## Running
- The helper workflow on redtrace-setb main re-runs failed jobs of `ci` only on branches starting with `case/flaky-`, only while the run attempt is below 3, with the built-in GITHUB_TOKEN (actions: write). h4 uses `case/fixed-h4` so it is never re-run.
- It is proven first on a throwaway branch `case/flaky-probe` (not scored): attempts 2 and 3 must start by themselves and their webhooks must reach Redtrace.
- Before scoring, every attempt and job of every case run is listed from the GitHub API and compared with what Redtrace recorded. Any missing webhook is reported and scoring waits.
- Only runs of workflow `ci` on the branches above are scored. The helper workflow's own jobs and the probe are never counted.
