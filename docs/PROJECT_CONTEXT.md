# Project context

## Description
Redtrace is a full-stack tool that connects to GitHub Actions, collects failed runs, and explains each failure with evidence: which recurring failure group it belongs to, whether it is likely flaky or a real regression, and which commits are the most likely suspects. It ships with Redtrace-Bench, an open benchmark of failed Java CI runs, and is evaluated against simple baselines.

## Goals
1. A deployed, tested, documented full-stack product (Spring Boot, PostgreSQL, React).
2. A reproducible public benchmark with labels whose source is recorded.
3. Honest evaluation: no accuracy or uniqueness claim without evidence.

## Constraints
- Solo student developer, about 12 weeks, beginner in Spring Boot and React.
- Windows 11 development machine.
- Prefer free-tier hosting.

## MVP
GitHub Actions only; Java/Maven (Surefire) repositories first; public repositories only; live webhooks plus public-repo backfill; fingerprinting, flaky detection, suspect ranking; evidence UI; GitHub login; benchmark and evaluation harness.

## Excluded from MVP
Gradle, other CI systems, private repositories, auto-fix, PR comments, LLM-generated diagnosis.

## Correctness approach
- Keep facts (log lines, test results, rerun outcomes) separate from estimates (probabilities, rankings).
- Evaluate flaky detection, suspect ranking, fingerprint grouping and failure-region extraction against baselines.
- Report pull-request runs and main-branch runs separately. On PR runs, blaming the newest commit is a very strong baseline.
- Hand-label a gold subset of about 100 failures; report label noise and confidence intervals.

## Research references (collected 2026-12-14; re-verify before relying on them)
- Flaky builds in GitHub Actions (2026 study, Java projects): https://arxiv.org/pdf/2602.02307
- Flake-aware culprit finding (Google, ICST 2023): https://research.google/pubs/flake-aware-culprit-finding/
- GitHub: reducing flaky builds: https://github.blog/engineering/infrastructure/reducing-flaky-builds-by-18x/
- Drain log parser: https://pinjiahe.github.io/files/pdf/research/ICWS17.pdf
- LogChunks (Travis build-log dataset): https://zenodo.org/records/3632351
- GHALogs (GitHub Actions log dataset): https://s3.eurecom.fr/docs/msr25_moriconi.pdf
- SZZ label problems: https://arxiv.org/pdf/1911.08938

## Existing benchmarks and tools (not a complete list)
- ci-triage: https://github.com/samiulhuda360/ci-triage
- rootcause benchmark: https://github.com/OrenSegal/rootcause/pull/43
- LogDx-CI: https://arxiv.org/html/2605.28876
- LogSage: https://arxiv.org/html/2506.03691v2
- SCOUT: https://arxiv.org/pdf/2603.23054
- GitBug-Java: https://arxiv.org/pdf/2402.02961
- Products: Trunk, BuildPulse, Mergify, Datadog, Buildkite Test Engine, Harness; small tools such as Kleore, FailBrief, Retestees.

## GitHub API facts to design around
- Job log download returns a redirect URL that expires after 1 minute and needs actions:read.
- Webhooks are signed with HMAC (X-Hub-Signature-256); compare in constant time.
- Installation tokens have a primary limit of at least 5,000 requests per hour, plus secondary limits (including 100 concurrent requests).
- Log retention is believed to be up to 90 days. Confirm in GitHub docs.
- Docs: https://docs.github.com/en/rest/using-the-rest-api/rate-limits-for-the-rest-api and https://docs.github.com/en/webhooks/using-webhooks/validating-webhook-deliveries

## Claims policy
No claim of uniqueness, accuracy or benchmark results until measured and documented.