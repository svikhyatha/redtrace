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
