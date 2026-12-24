# Harvester design

Note (2026-12-24): the harvester was built and piloted (docs/TESTING.md, Tasks 16 to 18), then parked when D-046 reset the scope: unauthenticated log downloads are refused by GitHub (D-040), and the app does not use it. This document is kept as the design record.

Status (2026-12-15): design approved for research, documentation and an unauthenticated pilot only. No harvester code, no GitHub token, no harvest and no dataset download exist yet. Items marked "verify in pilot" are assumptions.

## 1. Goal and non-goals
A reliable, reproducible, resumable pipeline that collects GitHub Actions run data from public Java/Maven repositories for Redtrace-Bench and for development. It is a data pipeline with a manifest, checksums and tests, not a download script.
Non-goals: private repositories, live webhooks (backend), labeling UI, any LLM use.

## 2. Modules and Java version
Planned single Maven build (reactor), Java 25 everywhere (set once in the root POM; CI will use JDK 25).
- github-client: plain Java library. JDK HttpClient, the Jackson 3 version that Spring Boot manages (tools.jackson 3.1.8 in the Task 7 build), SLF4J API only. No Spring. Public API uses its own immutable records, never Jackson types. Injectable: base URL, token supplier, Clock, Sleeper, HttpClient. Owns: auth and API-version headers, pagination, rate-limit handling, retry and backoff, log redirect download. Thread-safe, no static mutable state.
- harvester: command-line tool that depends on github-client. Owns repo selection, storage, checkpoints, labeling, sanitization.
- backend: Spring Boot. Joins the reactor later and wraps github-client in Spring beans. Moving backend is a separate approved task and its test (T-001) must still pass.
Compatibility evidence (Task 7): Spring Boot 4.1.3 builds and its test passes on Java 25.0.1. Boot-managed versions seen: Spring Framework 7.0.11, Jackson 3.1.8, JUnit 6.0.3, Mockito 5.23.0, Testcontainers 2.0.5, Hibernate Validator 9.1.6, Tomcat 11.0.27. Not yet verified on Java 25: Flyway, PostgreSQL JDBC driver, Testcontainers runtime (verify in Phase 1 with build and tests).

## 3. API endpoints (all GET; base https://api.github.com)
Headers: Accept application/vnd.github+json and a pinned X-GitHub-Api-Version value that is recorded in the manifest.
| Purpose | Endpoint | Notes |
|---|---|---|
| Find repos | /search/repositories | Own, lower limits: verify in pilot |
| Repo facts (license, fork, archived) | /repos/{owner}/{repo} | Public read |
| Maven check | /repos/{owner}/{repo}/contents/pom.xml | Public read |
| List runs | /repos/{owner}/{repo}/actions/runs | Up to 1,000 results per filtered search: slice by created date window, split a window that nears the cap |
| One run attempt | /repos/{owner}/{repo}/actions/runs/{run_id}/attempts/{n} | Verify in pilot |
| Jobs per attempt | /repos/{owner}/{repo}/actions/runs/{run_id}/attempts/{n}/jobs | per_page max 100 |
| Job log | /repos/{owner}/{repo}/actions/jobs/{job_id}/logs | 302 redirect, link expires after 1 minute |
| Budget check | /rate_limit | Does not count against the primary limit |
Authentication: the pilot is unauthenticated (60 requests per hour; docs say public resources can be read without authentication; this holds for runs and jobs but NOT for job logs, which returned HTTP 403 on two repositories, see D-038). A full harvest needs a token: fine-grained personal access token, Public repositories (read-only), no extra permissions, short expiry. Not created and not approved yet. The gh login token (repo and workflow scopes) must never be used. If a fine-grained token cannot read public Actions logs, the fallback is a classic token with no scopes, to be discussed before creating it.
Retention facts: logs and artifacts are kept 90 days by default; public repos can set 1 to 90 days; from 2026-10-01 the same limit applies to workflow runs, checks and statuses.

## 4. Pipeline rules
- Selection (scripted): public, not fork, not archived, Java, pom.xml at root, a workflow that runs Maven, license MIT/Apache-2.0/BSD, pushed in the last 14 days, at least 5 failed runs in 90 days. Limits are configurable (start: 100 repos, 60 failed runs per repo; ceiling 150 and 100). Per-repo cap so no repo dominates.
- Stage A: metadata of all completed runs (successes too) per 7-day created window. Only completed runs are saved; in-progress runs are re-fetched next pass.
- Stage B: for failed runs, jobs per attempt and gzipped logs of failed jobs. Also attempts of the same run, to see reruns.
- Pagination: per_page 100, loop until a short page; verify the collected count against total_count for the window.
- Deduplication: key (repo_id, run_id, run_attempt, job_id). Use repo_id, not the name, because repos get renamed.
- Incremental: per-repo, per-window checkpoint; a repeated run adds nothing new.
- Retries: exponential backoff with jitter for 5xx and secondary limits, a retry cap, no infinite loops. 404/410 are recorded and not retried. On the primary limit: wait until the reset time, never hammer.
- Missing logs: record log_status = expired, unavailable, too_large or truncated with the reason. Nothing is inferred. A per-log size cap applies.
- Atomic writes: write to a .part file in the same folder, fsync, then atomic rename; SHA-256 checksum in the manifest; leftover .part files are ignored and cleaned on start. JSONL is append-only and each line is a complete record.
- Disk guard: stop when free space falls below a configured threshold.
- Request budget and storage: estimates only (about 200 requests per repo at 60 failed runs, so about 20,000 requests for 100 repos, which is about 4 hours of the 5,000 per hour quota; logs perhaps 3 to 11 GB). The pilot measures real counts per run, job and log, and these numbers are replaced with measured ones.

## 5. Data layout (outside the repo)
redtrace-data\   (outside the repository)
- raw\ immutable API payloads and gzipped logs exactly as fetched
- processed\ derived tables and labels, regenerable from raw
- metadata\ repo list, selection-criteria snapshot, license manifest, checkpoints, schema version
- logs\ the harvester's own run logs (never tokens, headers or signed URLs)
Credentials are never stored in this folder, the repo, a .env file or the harvester logs. The token lives in a Windows user environment variable; the config file holds only the variable's name.

## 6. Labels (do not treat every failed run as a code defect)
Layer 1, observed facts from the API: conclusion (failure, timed_out, cancelled, startup_failure, action_required, skipped), attempt outcomes, failed job and step names, whether tests ran.
Layer 2, cause class (a label):
| Class | Meaning |
|---|---|
| CODE_REGRESSION | Test or compile failure caused by the change under test |
| FLAKY_TEST | Test that passes and fails on the same code |
| INFRA_NETWORK | Transient download or network failure: HTTP 429, HTTP 5xx, connection timeout, temporary connectivity failure (see D-043) |
| INFRA_RUNNER | Out of memory, disk full, runner crash, runner timeout |
| DEPENDENCY_RESOLUTION | Dependency artifact, version or repository genuinely missing or unavailable (see D-043) |
| CONFIG_WORKFLOW | Workflow YAML, permissions, missing secret, startup_failure |
| EXTERNAL_SERVICE | Third-party service the build calls (not a package or tool download) is down or rate-limited |
| STATIC_ANALYSIS | Lint, style or format check |
| NOT_A_FAILURE | cancelled, skipped, action_required |
| UNKNOWN | Evidence is insufficient or ambiguous; never forced into another label |
Each label also carries label_status (gold = human verified, silver = rule with evidence, candidate = heuristic, unknown) and label_source (rerun_flip, log_pattern, manual) plus evidence pointers.
Rules:
- CODE_REGRESSION is never final without human verification (gold). Anything automatic is a candidate.
- Flaky evidence strength: rerun_flip (same job fails then passes on the same commit) is the strongest automatic evidence, still silver. A cross-run flip on the same commit is weaker. A history failure rate alone is only a candidate.
- Reruns caused by action_required approval are NOT flaky evidence. startup_failure, cancelled and skipped are excluded from flaky labels.
- No observed flip never means "not flaky" (a 2026 study found flaky jobs among jobs that failed 10 reruns). Use "not_observed_flaky".
- Seed log patterns for infra classes come from that study's categories (network, dependency resolution, external environment, API unavailability, memory and disk). They are hypotheses to be checked against our own logs.

## 7. Security, sanitization, retention
- Never print or store: Authorization headers, tokens, temporary log download URLs (they carry a signature in the query string). Log only host and path, never the query. Exception messages and toString() mask secrets.
- Secrets in logs: GitHub masks secrets, but leaks happen. Scan every downloaded log for token and key patterns (GitHub token prefixes, AWS access key IDs, private key blocks, JWTs, secret-like values near keywords). A hit sets a quarantine flag; quarantined logs never leave the local raw folder.
- Raw data: local only, never committed (the repo .gitignore covers data and raw folders), restricted folder.
- Publishable data only after sanitization: redact emails, tokens, query-string URLs, IPs and user-name paths; pseudonymize actor logins with a salted hash; record sanitization_version. Publish only permissively licensed repos, with a license manifest.
- Retention: raw logs are kept until the benchmark is frozen and reviewed, then deleted or archived locally. Honor takedown requests from repo owners by removing that repo from all published artifacts.
- Token: read-only, short expiry, revocable, never passed on the command line.

## 8. Existing datasets (checked 2026-12-15; nothing downloaded)
| Dataset | License | Size | Decision |
|---|---|---|---|
| LogChunks, 797 Travis CI logs, 80 repos (zenodo.org/records/3632351) | CC BY 4.0 | 24.1 MB | Candidate for failure-region extraction tests; attribution required; download needs approval |
| GHALogs, 116k workflows, 25k repos, 20 languages, collected 2023-10 (zenodo.org/records/10154920) | CC BY-SA 4.0 (share-alike) | 143.4 GB: logs 142.3 GB, runs.json.gz 1.1 GB, repositories.json.gz 69.2 MB | Keep separate from Redtrace-Bench (share-alike). At most the 1.1 GB metadata for pipeline tests, only with approval. Do not download the logs archive. |
| Flaky builds in GitHub Actions study dataset, 1,960 Java repos (arXiv 2602.02307) | Not stated; project page says available upon request | Not stated | Not usable until written terms exist; its page contained template placeholders |
None of these licenses clearly grants rights to the contents of the original CI logs (third-party repositories). The same caution applies to our own harvest.

## 9. Pilot success criteria
Stage 1, automated tests against a local stub HTTP server (no network, no token):
- Pagination: multiple pages, all IDs unique, count equals total_count; a window near the 1,000 cap is split.
- Runs, jobs, attempts parsed into typed records; unknown fields tolerated; missing fields reported.
- Log download follows the redirect; stored gzip matches its checksum; no query string appears in any stored file or log.
- Missing logs: 404/410 and expired are recorded with a status and are not retried.
- Deduplication: a second run adds zero records and leaves existing files byte-identical.
- Checkpoints: killing the process mid-run and resuming produces the same final dataset as an uninterrupted run; no .part file remains.
- Retries: 502, 429 and secondary-limit responses trigger backoff, with a capped retry count and no infinite loop; primary-limit exhaustion makes the tool wait for the reset time.
- Security scan over all output folders: zero token-like strings, zero Authorization headers, zero signed URLs.
Stage 2, live unauthenticated pilot, only after Stage 1 passes and you approve: one small public Java repo, at most 10 failed runs, at most 40 requests (the unauthenticated limit is 60 per hour). Record actual requests per run, job and log, log sizes, and any response that differs from the docs. Replace the estimates in section 4 with measured numbers.
Stage 3: a token is created only after the pilot and with your approval.

## 10. Risks
| Risk | Prevention |
|---|---|
| Rate limit or ban | Sequential requests, header checks, wait for reset |
| Expired log link | Download immediately; record unavailable rather than guess |
| Corrupted or partial files | Atomic writes, checksums, resumable checkpoints |
| Secrets or personal data in logs | Scan, quarantine, local-only raw data, sanitize before publishing |
| Wrong labels | Candidate/silver/gold levels, action_required exclusion, human gold set |
| Sampling bias | Document: active, Java, Maven, Actions repos only |
| Licensing | License manifest, permissive repos only, dataset terms recorded |
| Token leak | Environment variable only, no header logging, expiry |
| Scope creep | Backend untouched until needed; pilot before scale |