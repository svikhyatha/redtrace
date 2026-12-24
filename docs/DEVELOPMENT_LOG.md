# Development log

## 2026-12-14

### Task 0 - Environment inspection (read-only)
PowerShell checks of OS, RAM, disk, tool presence and versions. Results are in PROJECT_STATE.md. Missing: gh, mvn, docker, psql. The firmware virtualization flag printed False, but systeminfo showed a running hypervisor, so the flag is unreliable.

### Task 1 - Follow-up checks
Checked javac, JAVA_HOME, where.exe java, git config, winget, systeminfo and WSL status. Error: a pasted command was joined to another line (wsl -l -vjavac -version) and triggered the WSL install prompt; it was cancelled and nothing was installed.

### Task 2 - Verify JDK, install GitHub CLI
javac 25.0.1; JAVA_HOME empty; git email set. Installed GitHub CLI 2.106.1 with winget.

### Task 3 - GitHub login and name check
Logged in with gh auth login (browser device flow). Name searches: failprint (2 existing public repos), redtrace (28), culpa (821). Chose Redtrace.

### Task 4 - Repository creation
Created the public repository svikhyatha/redtrace with gh and added .gitignore, .gitattributes, README and the initial docs. First commit 61e12ed pushed to origin/main. Verified: git log shows one commit, git ls-files lists 8 files, gh repo view shows PUBLIC and default branch main. Notes: LF-to-CRLF warnings are harmless because .gitattributes normalizes line endings. The local branch was created as master and renamed to main before the push. Block 4 was run twice; the second run found nothing to commit and the push reported everything up to date.
### 2026-12-15 Task 5 - Documentation status update
Updated NEXT_STEPS, DEVELOPMENT_LOG and PROJECT_STATE after the Task 4 push. Checked that the commit author uses the GitHub no-reply email.

### Task 6 - Editor extensions and Spring Initializr check
Installed vscjava.vscode-java-pack and vmware.vscode-boot-dev-pack in VS Code 1.145.2 (also pulled in the Gradle extension, unused). Initializr metadata: default Boot 4.2.0; offered 4.2.0, 4.1.3, 4.0.10 plus snapshots; default Java 17; Java 27, 25, 21 and 17 offered. Decisions D-009 and D-010.

### Task 7 - Generate Spring Boot skeleton
Generated with curl from start.spring.io (exit code 0, zip 16,317 bytes) into backend/. pom.xml shows Boot 4.1.3, java.version 25, starters webmvc, actuator, validation. mvnw test: BUILD SUCCESS in 22.6 s, 1 test, 0 failures. Warning logged as K-001.

### Task 8 - Run and verify
Ran the app bound to 127.0.0.1 through the SERVER_ADDRESS environment variable. Health returned 200 UP, unknown path returned 404, and /actuator exposes only health links. Graceful shutdown, and port 8080 was free afterwards.

### Task 9 - Commit skeleton and update docs
Committed backend/ with mvnw marked executable. Updated README, DECISIONS (D-009 to D-011), PROJECT_STATE, NEXT_STEPS and added TESTING.md.
### Task 10 - Harvester design proposal
Proposed Python, then revised to Java 25 after review (reuse of the GitHub client in the backend). Verified from GitHub docs: logs kept 90 days by default, filtered run listing capped at 1,000 results, log link expires after 1 minute, 5,000 requests per hour authenticated.

### Task 11 - Design documentation
Wrote docs/HARVESTER_DESIGN.md and decisions D-012 to D-020. Dataset review (no downloads): LogChunks CC BY 4.0 (24.1 MB); GHALogs CC BY-SA 4.0 (143.4 GB, collected 2023-10); flaky-builds dataset license not stated, available on request. Java compatibility evidence taken from the Task 7 build log. No code written, no token created.
Incident: the long paste was interrupted mid-command, so commit bf63ee4 contained HARVESTER_DESIGN.md, DECISIONS D-012 to D-020 and only the first NEXT_STEPS edit. NEXT_STEPS, PROJECT_STATE, TESTING and this log were completed in the follow-up commit. Lesson: paste long scripts in smaller pieces and check git diff --stat before committing.
### Task 12 - Maven reactor
Copied the Maven Wrapper from backend/ to the repository root and created a root pom (Java 25, pinned plugin versions, junit-bom 6.0.3) with modules github-client and harvester. Each module has one source file and smoke tests. mvnw test at the root: three reactor entries SUCCESS and BUILD SUCCESS; backend/ unchanged (git status clean for backend). Added IDE metadata entries to .gitignore.
### Task 12b - DECISIONS.md fix
Appended decision lines were glued to the previous line because the file had no trailing newline, and D-012 to D-021 ended up under Open. Split the merged lines and moved D-012 to D-021 under Decided (21 decisions, content unchanged). Lesson: append helpers must guarantee a leading newline.

### Task 13 - github-client core
Added GitHubClientConfig, GitHubClient (single GET), GitHubResponse, RateLimit, GitHubApiException (NotFound, RateLimited, Transient, Client) and SafeUris, plus 17 new tests against a local stub HTTP server. Risk analysis done first: token sent to another host, plain http, token leaked through a redirect, signed log URL in logs, token in error text, rate limit mistaken for a real 403, malformed headers, I/O failures. github-client now has 18 tests and harvester 2; BUILD SUCCESS in 10.75 s on Java 25.0.1. Decisions D-022 and D-023. Known limit: only the delta-seconds form of Retry-After is parsed.

### Task 14 - Retry, rate-limit waiting, pagination
Added Sleeper, GitHubRequester, RetryPolicy, RetryingRequester, LinkHeader and Paginator with 29 new tests (47 total in github-client). Risk analysis first: retrying non-idempotent or permanent failures, hammering a failing server, rate-limit bans, silent data loss from bad Link headers, token sent to another host through a next link, swallowed interrupts. Decisions D-024 and D-025. BUILD SUCCESS in 6.6 s, no real sleeping. Known limits: silent long waits (retry observer planned), no proactive throttling, only the seconds form of Retry-After.

### Task 15 - Wait listener, request budget, proactive throttling
Added WaitEvent, WaitListener, RequestBudgetExceededException, BudgetedRequester and ThrottlingRequester, and rewrote RetryingRequester to report waits (behavior unchanged; the 16 existing retry tests passed). 18 new tests, 65 in github-client. Decisions D-026 to D-028.
Incident: the first build failed with two compile errors in code I had not run: a record component named wait (not allowed in Java) and a missing Optional import in a test. Fixed by renaming the component to delay and adding the import; nothing had been committed. Lesson: compile and run new code before documenting it as verified.
Plan correction: the live pilot needs four more tasks first: log download (16), secret scanner (17), storage and checkpoints (18).

### Task 16 - Log download
Added GitHubPaths, LogLocationPolicy, LogStatus, LogDownloadResult and LogDownloader with 28 new tests (93 in github-client, harvester 2). Risk analysis first: token sent to the storage host, signed URL in logs, redirect to a private or local address, path injection through repository names, oversized or compressed-bomb logs, half-written files, expired links, temporary failures recorded as a property of the log, repeated downloads. Decisions D-029 to D-031. Passed on the first run; BUILD SUCCESS in 6.4 s. Known limits: no DNS checks, unusual IP spellings untested, real redirect format unverified until the pilot.

### Task 17 - Secret scanner
Added SecretScanner to the harvester module with 17 tests (harvester 19, github-client 93). Risk analysis first: the scanner leaking what it finds, a secret on a window boundary, slow input, noise from masked or placeholder values, over-quarantining, memory growth, invalid bytes, redaction mangling text. Decisions D-032 to D-034. Passed on the first run; BUILD SUCCESS in 6.2 s. Known limits: unknown formats, obfuscated and line-split secrets are missed; MEDIUM thresholds are untuned.

### Task 18 - Lean storage pipeline, command line and unauthenticated pilot
Applied a critique of the previous days: too much safety plumbing before any real data. Cut the separate manifest and checkpoint files (the filesystem is the state), kept atomic writes, the byte cap, the secret scan and the request budget. Added ArtifactStore, Json, HarvestOptions, HarvestSummary, RepoHarvester, a real HarvesterMain, three new path builders, and 29 tests (github-client 96, harvester 48). Built and tested on the first run, no failures. Pinned maven-jar-plugin to 3.5.1 after Maven warned about the missing version.
Pilot on alibaba/druid without a token: 13 requests, 10 failed runs and 10 job lists stored, log download refused with HTTP 403 (not a rate limit). 7 of the 10 newest failed runs (about 40 to 57 days old) had no job lists; cause unknown. Decisions D-035 to D-037.
Honest scoreboard: infrastructure complete for one repository; real data is 10 run records and 10 job lists; 0 logs, 0 labels, 0 benchmark results.

### Unauthenticated 403 investigation
Reproduced with one direct request and one run on a second repository: GitHub returns 403 Must have admin rights to Repository. for unauthenticated job-log requests on public repositories. Ruled out rate limiting, expired or mishandled redirects and header forwarding. Our code did not cause the 403; the real gap was that response bodies were discarded, so the report had to guess. Added GitHub's message field to client errors (D-039) with 8 tests; the tests caught a regex bug before it mattered. Token options researched with sources; nothing could verify which token type can download logs of someone else's public repository, and no token was created. Decisions D-038 and D-039.

### Never-ran runs
A screenshot of one old druid run plus a local check of all 11 stored runs showed that 7 of the 10 listed druid failures never ran (fork pull requests that expired after 30 days, no jobs). Retracted the earlier worry that job data expires early, and corrected the data counts: 4 runs really failed (9 failed jobs, all in the Maven build step, all fork pull requests). Decisions D-040 and D-041.

### Rerun probes
Two throwaway probes (no code added to the repository) showed that run_attempt above 1 is mostly an approval artifact for fork pull requests: attempt 1 is action_required with zero jobs. Only 1 of 6 sampled runs was a real fail-then-pass, so the earlier count of 140 reruns overstates the rerun signal. Retracted a reasoning step about dubbo (a listing only shows each run's final attempt). Decision D-042. Pilot budget 38 of 40 used.

### After 2026-12-16
The log stops here. Later work (the MVP analyzer and its evaluation, backend, pages, GitHub App, queue, deployment and flaky-test detection) is recorded decision by decision in docs/DECISIONS.md (D-041 to D-075), with the current summary in docs/PROJECT_STATE.md.
