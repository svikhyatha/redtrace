# Redtrace Evaluation Definition (v1)

Written 2026-12-17, before any baseline or analyzer was run on Set A.
After the baselines are frozen (git tag baseline-frozen), this file changes only through a decision entry in DECISIONS.md.
No accuracy figure exists. None may be claimed from Set A or Set B (section 8).

## 1. Sets
- Set A: real failures, hand-labeled from public GitHub Actions logs. A development set, too small to hold out.
- Set B: controlled failures injected into our own repo. Planned in ROADMAP.md, not built yet.
- Set A and Set B are always reported in separate tables and never pooled.

## 2. Set A facts
- 11 jobs from 9 runs. All labels are high confidence (medium confidence is never ground truth).
- Class counts, jobs / runs: STATIC_ANALYSIS 4 / 2, INFRA_NETWORK 5 / 5, CODE_REGRESSION 1 / 1, UNKNOWN 1 / 1.
- DEPENDENCY_RESOLUTION and CONFIG_WORKFLOW have no real examples. They can only be tested on Set B.
- Distinct causes: 5 (Checkstyle violation in accumulo, Checkstyle violation in druid, HTTP 429 on the Maven wrapper download, ETIMEDOUT on an image fetch, one failing zookeeper test) plus one UNKNOWN.
- Jobs in one run share a cause. Report both job counts and run counts.
- Logs stay outside git. eval/set-a/manifest.csv maps each labeled job to its source file, entry, size and sha256.
- Verified 2026-12-17: for every zip, the job log durations show no mismatch against the job durations in candidate-jobs.csv (30 s tolerance).

## 3. Evidence-hit
Excerpt: the log lines a system returns as the cause.
- Cap: B1 and B2 return 1 line. The analyzer returns at most 10 lines. Mean excerpt length is reported next to every hit rate, because returning the whole log would always hit.
- Cleanup, fixed, applied to excerpt lines and log lines: strip the leading log timestamp, strip ANSI color codes, trim whitespace. Nothing else: no case folding, no regex, no stemming.
- Hit: at least one excerpt line contains at least one gold phrase of that job as an exact substring after cleanup. Matching is per line, never across lines.
- Gold phrases live in eval/set-a/evidence-gold.csv, one row per job: phrase, why (the reason it establishes the cause), match_mode (exact_after_cleanup for every row), occurrences (lines of the job log containing it).
- A gold phrase must occur in 1 to 5 lines of its job log, checked by script. It must be text that shows the failure, not a generic word or number. Checkstyle, [ERROR] and 429 alone are invalid (429 also matches commit hashes and download speeds in these logs).
- An equivalent phrase besides the main one needs its own written reason. None exist today.
- UNKNOWN jobs have no gold phrase and are excluded from evidence-hit. Evidence-hit n = 10 jobs from 8 runs.

## 4. Class scoring
- Per-class precision and recall, always with n (jobs and runs). No single accuracy percentage for Set A.
- A confusion matrix per set.
- Only classes with at least one true example in the set are scored.

## 5. Right for the right reason
For every system that outputs both a class and an excerpt, report this table (jobs and runs):
- class correct and evidence hit: right for the right reason
- class correct and evidence miss: accidental
- class wrong and evidence hit
- class wrong and evidence miss

## 6. Baselines
- B0: always UNKNOWN. Class only.
- B1: evidence only, no class. The excerpt is the first line containing [ERROR]. Scored on evidence-hit only.
- B2: keyword rules, class and evidence.
  - Input: only lines containing ERROR, Error:, FAIL, Exception, error:, timed out or ETIMEDOUT (after cleanup).
  - A fixed keyword list per class. Keywords must be failure text, never bare numbers or product names.
  - Fixed class priority order: CONFIG_WORKFLOW, STATIC_ANALYSIS, DEPENDENCY_RESOLUTION, INFRA_NETWORK, CODE_REGRESSION. The first class with a match is chosen and its first matching line is the excerpt. No match gives UNKNOWN. The official B2 result always uses this fixed order. The 120-order analysis is a robustness report only, and the best-performing order is never selected.
  - For every job B2 also records: every class with at least one match (count and first matching line), the chosen class, an unambiguous flag (exactly one class matched), and priority robustness, the share of all 120 priority orders of the five classes that give the correct class.
  - Written from general Maven and CI knowledge and not edited after seeing results. It is not blind: its authors had read the Set A logs. Record this limit with any B2 result.
  - The keyword list is eval/baselines/b2-keywords.txt. Frozen by a commit tagged baseline-frozen that contains that file only.
- The analyzer must beat B2 to claim any value. If it does not, report that.

## 7. Fingerprint
Report counts of false merges and false splits (rules in ROADMAP.md section 4).
Same-cause groups in Set A, used as the reference: the 3 zookeeper website-site runs, the 2 druid HTTP 429 runs, and the jobs inside each Checkstyle run.

## 8. What is not claimed
- Set A is a development set of 11 jobs. Results on it are counts and a list of errors, not accuracy.
- Set B is written by the same person who writes the rules, so it is optimistic. It supports only the claim that the rules detect those injected faults in that setup, with the development and held-out parts fixed before the rules are finalized (ROADMAP.md section 3). It supports no claim about real CI.
- One labeler. A blind re-label of a sample after at least 3 days reports self-agreement.
- No token is used or requested.
