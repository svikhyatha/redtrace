# Redtrace Roadmap

Status: MVP done (D-046 scope, held-out runs 7 and 9 done). Scope reopened by D-068 on 2026-12-22: sections 7 and 8.
This file is the plan. If code and this file disagree, fix one of them in the same commit.
No accuracy figure exists yet. None may be claimed until section 4 has produced it.

## 1. Product

Redtrace takes a failed CI job log, finds the lines that show the cause, assigns a failure class, and groups recurring failures by fingerprint.

Input: a log the user pastes or uploads (public repos only, the user supplies the log).
Output: failure class, evidence lines, fingerprint, and a list of recurring failures.

### MVP features
- analyzer: plain Java library with a command-line tool (log file in, JSON out). Cleans the log, finds the failing step, extracts evidence lines, classifies, fingerprints.
- backend: Spring Boot, PostgreSQL, Flyway. POST /analyses, GET /analyses, GET /analyses/{id}, GET /groups.
- frontend: React, 3 pages. Submit a log, analysis detail, recurring failures.
- evaluation harness: runs the analyzer and the baselines on Set A and Set B and prints per-class counts, a confusion matrix and evidence-hit.

### Classes evaluated in the MVP
CODE_REGRESSION, STATIC_ANALYSIS, DEPENDENCY_RESOLUTION, INFRA_NETWORK, CONFIG_WORKFLOW, UNKNOWN.
The other classes in D-016 and D-043 stay documented and are not evaluated.
FLAKY_TEST is not a log label. One log cannot show flakiness. It would be a history check (same commit or same test, both pass and fail) and it is the first thing cut if time runs short.

### Out of scope
OAuth, multi-user, LLM diagnosis, commit-suspect ranking, more harvesting, harvester changes (bug fixes only).
GitHub App, webhooks, queue and deployment were out of scope for the MVP and are now in section 7 (D-068).

## 2. Ground truth: what exists today

- 14 labeled jobs: 9 in gold-labels-v0.csv (6 high, 3 medium) and 5 in gold-labels-v1.csv (all high).
- Medium confidence is never ground truth. Usable today: 11 high-confidence jobs.
- The 14 jobs come from 9 distinct runs. Jobs in one run share a cause. The 3 zookeeper website-site runs are one repeated failure. Observations are counted per run and per failure pattern, never per job.
- Verified 2026-12-17: no CI job logs exist under redtrace-data. Only 5 harvester run logs (logs\harvest-*.txt) exist. The 14 labels have no fixture files yet.
- M1 starts by re-saving logs from the browser (signed in, no token). One log per distinct high-confidence run first (9 runs), more only if cheap. Capped at 3 hours. A label without a saved log is dropped from Set A.
- Full logs stay outside git (redtrace-data\fixtures). Only a small manifest (run id, job id, label, sha256) may be committed.

## 3. Evaluation design

### Set A: real failures (hand-labeled)
- The logs from section 2. Single labeler.
- Too small to hold out, so it is a development set. Report counts and the list of errors only. No accuracy percentage and no claim about CI in general.
- After at least 3 days, re-label a sample blind and report self-agreement.

### Set B: controlled failures
- A small public repo of our own. Faults are injected by script: failing assertion, Checkstyle violation, nonexistent dependency version, broken workflow config, connection timeout. The label is the injected fault.
- Set B is written by the same person who writes the rules, so it is optimistic by construction. It supports only this claim: the rules detect these injected faults in this setup. It supports no claim about real CI.
- Logs are downloaded by hand from the browser. No token is needed. A token would need a new, separate, explicit approval. None exists and none is requested.
- The development part and the held-out part are fixed before the rules are finalized. The held-out part is run once, after the rules are frozen.

### Separation rules
- Set A and Set B are reported in separate tables and never pooled into one number.
- Every table shows n.
- No item appears in both sets.

### Baselines (scored on the same sets)
- B0: always UNKNOWN (class only).
- B1: first [ERROR] line as evidence (evidence-hit only). D-045 shows why this is weak.
- B2: simple keyword baseline. A fixed list of about 20 keywords or regexes per class, applied to the whole log in a fixed priority order. Output is the class and the matching line as evidence. Written and frozen before the analyzer rules are written, so it is not tuned to lose.
- Redtrace must beat B2 to claim any value. If it does not, we report that.

### Metrics (measured, no promised targets)
- Per-class precision and recall, with n.
- Confusion matrix per set.
- Evidence-hit: does the extracted excerpt contain the line that shows the real cause?
- Fingerprint: counts of false merges and false splits.
- Analysis time per log.
- A written list of every failure Redtrace gets wrong.

## 4. Fingerprint rules (conservative)

The fingerprint is built from the evidence lines, not the whole log.
Principle: when unsure, do not normalize. A false split costs less than a false merge.

Normalize only genuinely volatile data:
- timestamps and elapsed times or durations
- ANSI color codes
- commit SHAs
- GitHub run, job and attempt ids
- random runner temp-directory names
- memory addresses and object hashes

Preserve:
- repo-relative file paths and module names
- class, test and method names
- error and exception identifiers, Maven plugin goals, rule names
- artifact coordinates and versions
- HTTP status codes and exit codes
- line numbers (known limit: the same failure may split across commits, and this is counted as a false split)

Every normalization rule needs a test with a case that must stay different.
Check: the 3 zookeeper website-site runs share a fingerprint, and distinct failures in Set A and Set B do not.

## 5. Milestones (all dates are targets, today is 2026-12-17)

- M0, Dec 17-18: this file, D-046, analyzer input and output format written down. Exit: committed.
- M1, Dec 18-22: re-save fixtures (cap 3 hours), write and freeze B0, B1, B2, build the analyzer command-line tool with draft rules and the fingerprint. Exit: the tool prints JSON for every saved fixture and the baselines are scored.
- M2, Dec 22-26: Set B (repo, injected faults, hand-downloaded logs, development and held-out split fixed). Backend skeleton. Check Docker and PostgreSQL in the first hour.
- M3, Dec 26-Jan 2: backend endpoints, persistence, tests. Testcontainers only if Docker works.
- M4, Jan 2-8: React 3 pages and the recurring-failures view.
- M5, Jan 8-12: freeze rules, run the held-out part of Set B once, fill the Set A table, self-agreement re-label, error list.
- M6, Jan 12-15: README with results and limits, screenshots, buffer.

Time assumption: about 4 focused hours a day next to DSA practice. React in about 5 days for 3 pages is tight.

### Cut order if time slips
1. flaky-candidate column
2. run-URL submission
3. Testcontainers
4. UI page 3

Never cut the evaluation. The evaluation makes the project defensible and the UI makes it demoable. Both are needed by 2027-01-15.

## 6. Rules that stay in force
- Docs in the repo are the source of truth.
- No accuracy or uniqueness claim without measurement.
- No new features or infrastructure beyond this file without a new decision entry.
- No personal access token is created, requested or used. The GitHub App key and webhook secret follow D-068: environment variables only, never in the repository, logs or chat.

## 7. After the MVP: build now (D-068)

Order is fixed. Each phase ends with tests, a real run, and README, DECISIONS and this file updated. After phase 3, stop building features.
The analyzer is A2 and does not change. The evaluation does not change.

### Phase 1: GitHub App (synchronous). Done 2026-12-23 (D-069)
0. D-068 and this section.
1. POST /github/webhook: verify X-Hub-Signature-256 (HMAC-SHA256 of the raw body, constant-time compare), body size limit, only failed workflow_job events. Off when the App is not configured.
2. Read the payload: installation, repository, job id, run id, attempt, commit SHA, run link.
3. Migration V3: github_job_id (unique) and github_repo. The same job is stored once.
4. App login: RS256 JWT with the App key, exchanged for an installation token, cached until shortly before it expires.
5. Download the job log with that token, cut to the existing 1,000,000-character limit, keeping the end.
6. Analyze with A2 through AnalysisService and store it.
7. Post a check run: class as title, evidence lines as summary, conclusion neutral.
8. Real run on svikhyatha/redtrace-setb through a smee.io proxy: a re-run failed job gets a check run, a redelivered webhook adds no row.
9. README, DECISIONS, this file.
Known limit: the work runs inside the webhook request and GitHub waits 10 seconds. Phase 2 fixes it.

### Phase 2: job queue. Done 2026-12-23 (D-070)
Webhook stores a job row and answers at once. A worker takes jobs with FOR UPDATE SKIP LOCKED (D-003), retries with backoff, and gives up after a fixed number of tries. Idempotent: one job id is processed once.

### Phase 3: deployment. Done 2026-12-24 (D-071, D-072, D-073)
Dockerfile and docker-compose (app and PostgreSQL). A free host with HTTPS, rate limiting on the public endpoints, CI that deploys on push to main. Result: a live link.
Docker is not installed on the development laptop: images are built in CI.
Live at https://redtrace-mml5.onrender.com (Render free and Neon free). Render deploys once the CI job build has passed. Real run: the k08 re-run got a check run 10 seconds after the job failed. Feature work stops here.

## 8. Future scope (not built)

Also in the README (Future scope).
1. Flaky-test detection from run history: the same test fails and then passes on the same commit SHA. Measured with precision and recall against hand-checked cases. BUILT 2026-12-24 (D-074, D-075): results in eval/flaky/RESULTS.md.
2. GitHub OAuth login, a dashboard per repository and failure trends over time.
3. A3 rules for the configuration failures A2 still misses and for Java-version failures, tested on a new held-out set (A2 already added the network, DNS and timeout rules, D-064).
4. Optional LLM fallback only for UNKNOWN results, scored on the existing evaluation against rules only.
5. Gradle support: a second failing-step and evidence parser for Gradle output, with its own labeled cases.
