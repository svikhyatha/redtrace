# Testing

## Current state (2026-12-24)
| Part | Tests | Command |
|---|---|---|
| analyzer | 207 | `.\mvnw.cmd -B -pl analyzer test` |
| github-client, harvester | 101, 51 | `.\mvnw.cmd -B test` |
| backend | 126, of which 26 run real SQL | `.\mvnw.cmd -B -pl backend -am test` |
| frontend | 14 | `npm test` in frontend/ |

The SQL tests are skipped unless `REDTRACE_DB_TEST=true`, `REDTRACE_DB_PASSWORD` is set and PostgreSQL is running; GitHub Actions runs them on every push with a temporary PostgreSQL 19, plus a smoke test of the jar and of the Docker image. Testcontainers was dropped from the plan (no Docker on the development laptop); the evaluations of the rules are in docs/RESULTS.md and eval/flaky/RESULTS.md. The test log below covers the early tasks and is kept as a record.

## Strategy (initial)
Define expected behaviour before testing. A feature is complete only when its important behaviours pass. Planned layers: unit, integration (Testcontainers with PostgreSQL), API, frontend, evaluation of algorithms against the benchmark, plus negative, boundary, security and performance tests where relevant.

## Test log
| ID | Test case | Expected | Actual | Status | Notes |
|---|---|---|---|---|---|
| T-001 | Spring context loads (RedtraceBackendApplicationTests, run with mvnw test) | Context starts, test passes | Tests run: 1, Failures: 0, Errors: 0 (Task 7, 2026-12-15) | Pass | Generated starter test |
| T-002 | GET /actuator/health on localhost | HTTP 200 with status UP | HTTP 200, status UP, groups liveness and readiness (Task 8) | Pass | Manual |
| T-003 | GET /does-not-exist (negative) | HTTP 404 | HTTP 404 with JSON error body (Task 8) | Pass | Manual |
| T-004 | GET /actuator (exposure check) | Only health endpoints exposed | Links: self, health, health-path (Task 8) | Pass | Manual |

## Known gaps
- T-002 to T-004 were run by hand. Later covered automatically: the CI jar smoke test checks health and the pages.
- K-001: Mockito self-attaching agent warning in test output. No test failure.
## Planned: harvester pilot criteria
Stage 1 stub-server tests and the Stage 2 live unauthenticated pilot are defined in docs/HARVESTER_DESIGN.md section 9. Results will be added to the test log above.
## Reactor smoke tests (Task 12)
| ID | Test case | Expected | Actual | Status |
|---|---|---|---|---|
| T-005 | github-client JavaVersionTest: JVM is Java 25 or newer | Pass | Tests run: 1, Failures: 0 (Task 12) | Pass |
| T-006 | harvester HarvesterMainTest: banner names the tool; JVM is Java 25 or newer | Pass | Tests run: 2, Failures: 0 (Task 12) | Pass |

## github-client core tests (Task 13)
Run with .\mvnw.cmd test at the repository root against a local stub HTTP server (no network, no token).
| ID | Test case | Expected | Actual | Status |
|---|---|---|---|---|
| T-007 | GitHubClientConfigTest (3 tests): reject non-loopback http, user info, query and relative base URLs; accept https and loopback http; toString hides the token and never calls the supplier | Pass | Tests run: 3, Failures: 0 | Pass |
| T-008 | GitHubClientTest (14 tests): required headers, no Authorization without a token, bearer token when set, rate-limit parsing, malformed rate-limit headers ignored, 404 and 410, 403 with exhausted quota, 429 with Retry-After, plain 403, 5xx, 422, redirect not followed and Location hidden, messages never contain token or query, host-escaping paths rejected, I/O failure | Pass | Tests run: 14, Failures: 0 | Pass |
Not covered by the Task 13 tests (retry and pagination are in the Task 14 section below): log download, Retry-After in HTTP-date form.

## github-client retry and pagination tests (Task 14)
All run with .\mvnw.cmd test at the repository root; no network, no token, no real sleeping.
| ID | Test case | Expected | Actual | Status |
|---|---|---|---|---|
| T-009 | RetryingRequesterTest (16 tests): no sleep on success; transient retry; backoff doubles and is capped; jitter; gives up after max attempts; NotFound and Client never retried; wait follows Retry-After, reset time or the default plus margin; Retry-After wins over the reset time; reset in the past; wait above the maximum is not slept; interrupt restores the flag; unexpected exceptions propagate; policy validation | Pass | Tests run: 16, Failures: 0 | Pass |
| T-010 | LinkHeaderTest (7 tests): next converted to path plus query, percent-encoding kept, next among other relations, last page, missing or blank header, malformed next link fails loudly, unparseable header fails loudly | Pass | Tests run: 7, Failures: 0 | Pass |
| T-011 | PaginatorTest (6 tests): follows next links in order, single page, page limit throws instead of truncating, loop detected, error on a later page gives no partial result, maxPages validation | Pass | Tests run: 6, Failures: 0 | Pass |
Totals after Task 14: github-client 47 tests, harvester 2 tests, BUILD SUCCESS.

## github-client wait, budget and throttle tests (Task 15)
All run with .\mvnw.cmd test at the repository root; no network, no token, no real sleeping.
| ID | Test case | Expected | Actual | Status |
|---|---|---|---|---|
| T-012 | WaitEventTest (2 tests): query and fragment stripped from the path; plain path unchanged | Pass | Tests run: 2, Failures: 0 | Pass |
| T-013 | RetryingRequesterListenerTest (4 tests): transient retry and rate-limit retry are reported before sleeping with a query-free path; success reports nothing; a failing listener propagates and nothing is slept | Pass | Tests run: 4, Failures: 0 | Pass |
| T-014 | BudgetedRequesterTest (4 tests): counts failed calls; refuses the request that would exceed the cap; retry never retries an exhausted budget; non-positive cap rejected | Pass | Tests run: 4, Failures: 0 | Pass |
| T-015 | ThrottlingRequesterTest (8 tests): pass-through when nothing is known; no wait above the reserve; waits until reset at the reserve; no wait if the reset has passed; fails without calling GitHub when the reset is too far; search and core buckets independent; throttle reported with a query-free path; invalid settings rejected | Pass | Tests run: 8, Failures: 0 | Pass |
Totals after Task 15: github-client 65 tests, harvester 2 tests, BUILD SUCCESS.
Not covered yet: log download, throttling when the resource header name differs from core or search, multi-threaded use.

## github-client log download tests (Task 16)
All run with .\mvnw.cmd test at the repository root against a local stub server; no network, no token, no real sleeping.
| ID | Test case | Expected | Actual | Status |
|---|---|---|---|---|
| T-016 | GitHubPathsTest (4 tests): builds the job-logs path; accepts dots, underscores and hyphens; rejects names that could change the path (.., slashes, spaces, empty, ?, #, backslash, %2e%2e, null); rejects non-positive job IDs and never echoes bad input | Pass | Tests run: 4, Failures: 0 | Pass |
| T-017 | LogLocationPolicyTest (8 tests): public https accepted; plain http, user info, local names, private and loopback literals rejected; test policy allows only loopback; reason never echoes the URL; relative and null rejected | Pass | Tests run: 8, Failures: 0 | Pass |
| T-018 | LogDownloaderTest (16 tests): stores gzip with sizes and checksum; storage request carries no credentials; signed URL absent from results; API 404 and 410 give NOT_FOUND and EXPIRED without contacting storage; storage 404 is UNAVAILABLE and not retried; temporary storage failure retried with a fresh link and backoff; gives up after max attempts with FAILED; declared and streamed oversize give TOO_LARGE with no file; gzip-encoded body stored as one gzip layer; existing target not downloaded again; strict policy rejects a loopback location without contacting it; non-redirect API response is UNAVAILABLE; rate-limited API error propagates; leftover .part file replaced | Pass | Tests run: 16, Failures: 0 | Pass |
Totals after Task 16: github-client 93 tests, harvester 2 tests, BUILD SUCCESS.
Not covered: a public host name that resolves to a private address; unusual IP spellings; multi-threaded use; the real GitHub redirect format (verify in the pilot).

## harvester secret scanner tests (Task 17)
Run with .\mvnw.cmd test at the repository root. All fake secrets are assembled at runtime; no network, no token.
| ID | Test case | Expected | Actual | Status |
|---|---|---|---|---|
| T-019 | SecretScannerTest (17 tests): clean Maven log has no findings; both GitHub token formats; AWS access key ID; private key blocks; JWT needs review but does not quarantine; URL with embedded password; generic assignment needs review; placeholders, masks and secret expressions ignored; line numbers; result never contains the secret; redaction keeps surrounding text; generic redaction keeps the key name; token across the window boundary found exactly once; 3 MB line scans within the time limit; gzip file with invalid UTF-8; findings capped at 1,000 while counting continues; empty input | Pass | Tests run: 17, Failures: 0 | Pass |
Totals after Task 17: github-client 93 tests, harvester 19 tests, BUILD SUCCESS.
Not covered: unknown token formats, obfuscated or line-split secrets, the false-positive rate on real logs (measure in the pilot).

## harvester pipeline tests and the pilot (Task 18)
Automated tests run with .\mvnw.cmd test at the repository root against a local stub server; no network, no token.
| ID | Test case | Expected | Actual | Status |
|---|---|---|---|---|
| T-020 | GitHubPathsRunsTest (3 tests): repository, failed-runs, jobs and log paths; numeric bounds; bad names rejected without echoing them | Pass | Tests run: 3, Failures: 0 | Pass |
| T-021 | ArtifactStoreTest (4 tests): atomic write that never overwrites; stale .part file replaced; non-positive IDs and bad stamps rejected; documented layout | Pass | Tests run: 4, Failures: 0 | Pass |
| T-022 | HarvestOptionsTest (7 tests): defaults; all options; required options; malformed repositories; number bounds; unknown, missing and duplicate options never echo values; token variable name validation | Pass | Tests run: 7, Failures: 0 | Pass |
| T-023 | RepoHarvesterTest (14 tests): stores repo, runs, jobs and logs with metadata and checksums; second run makes only the listing requests and changes nothing; an interrupted run resumes to the same files as an uninterrupted run; a secret quarantines the log and is never copied into metadata, report or progress; expired log recorded and not requested again; refused log downloads stop further log requests while metadata continues; stored log without metadata recovered with no request; leftover .part files; max-runs limit; unexpected response shape; unknown repository writes nothing; truncated job lists counted; reruns use the attempt number; no token or signed URL in any stored text and no credentials sent to log storage | Pass | Tests run: 14, Failures: 0 | Pass |
| T-024 | HarvesterCliTest (4 tests): invalid arguments give exit code 2 and usage; missing token variable names only the variable; end to end against the stub writes data and one report; exhausted budget gives exit code 3 and a report | Pass | Tests run: 4, Failures: 0 | Pass |
Totals after Task 18: github-client 96 tests, harvester 48 tests, BUILD SUCCESS.

### Live pilot P-001 (2026-12-15, no token, alibaba/druid)
| Check | Expected | Actual | Status |
|---|---|---|---|
| Repository, runs and jobs endpoints without a token | Work | Worked: 1 repository, 1 runs listing, 10 job listings | Pass |
| API version 2022-11-28 | Accepted | Accepted | Pass |
| Log download without a token | Unknown | HTTP 403 with 47 of 60 requests remaining, so not a rate limit; further log requests were skipped | Finding |
| Requests used | at most 40 | 13 | Pass |
| Stored | runs, jobs | 10 runs, 10 job lists, 0 logs, 0.2 MB | Pass |
| Failed runs with job lists | all | 3 of 10; the 7 older ones (about 40 to 57 days) returned none: they never ran (fork pull requests that expired after 30 days waiting for approval), see D-040 | Explained |
Not verified: real redirect format, real log sizes, the secret scan on real logs, the rate-limit headers on a 403 for logs.

## unauthenticated log 403 investigation (2026-12-15)
| ID | Test case | Expected | Actual | Status |
|---|---|---|---|---|
| T-025 | GitHubClientErrorDetailTest (5 tests): GitHub's message appended without the rest of the body; query string never in the message; very long message truncated; escaped newlines and quotes cleaned; body without a message adds nothing | Pass | Tests run: 5, Failures: 0 (first run found a regex bug that dropped long messages; fixed) | Pass |
| T-026 | HarvestSummaryTest (3 tests): refused log downloads name the status and GitHub's message; no detail says so; no refusal line without a refusal | Pass | Tests run: 3, Failures: 0 | Pass |
Totals: github-client 101 tests, harvester 51 tests, BUILD SUCCESS.

### Live pilot P-002 (2026-12-15, no token)
| Check | Expected | Actual | Status |
|---|---|---|---|
| Direct request to the job-log endpoint (alibaba/druid job) | Unknown | HTTP 403, body Must have admin rights to Repository., no Location header, 46 of 60 requests remaining | Finding |
| Harvest of apache/accumulo, 1 run, 6 request cap | Logs download or are refused | Refused with the same 403 and message, 4 requests used, report now prints GitHub's message | Finding |
Pilot budget used: 18 of 40 requests (13 + 1 diagnostic + 4).

### Live pilots P-003 and P-004 (2026-12-15, no token)
| ID | Check | Expected | Actual | Status |
|---|---|---|---|---|
| P-003 | Rerun probe: newest 100 runs of 10 repositories, 1 request each, existing github-client, throwaway program outside the repository | Rerun fields exposed in the runs list | 10 of 10 repositories returned runs, 0 errors; 7 repositories had runs with run_attempt above 1 (140 runs, all with previous_attempt_url); final conclusions success 100, failure 26, cancelled 14; repositories with at least 5 reruns: dubbo 55, skywalking 43, zookeeper 28 | Pass |
| P-004 | Attempt 1 of 6 rerun runs (6 job lists, then 3 run objects and 1 attempt 2 job list) | Attempt 1 failed in real reruns | 1 real fail-then-pass (zookeeper website-site); attempt 1 was action_required for 3 runs (approval artifacts); 2 more had no jobs; flaky labels established: 0 | Finding |
Requests: 20 (10 + 6 + 4); pilot budget used 38 of 40. GitHub's own hourly counter showed 6 more requests than ours, probably other traffic on the same IP (unverified).
Limits: repositories chosen by hand; newest-100 windows span 0.0 to 132.8 days; 6 sampled runs are not a rate.