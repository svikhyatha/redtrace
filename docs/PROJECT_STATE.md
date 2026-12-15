# Project state

Last updated: 2026-12-15 (Task 18 and pilot)

## Summary
Redtrace is finishing Phase 0. A generated Spring Boot skeleton exists in backend/ (health endpoint only); no Redtrace features are implemented.

## Environment (verified from command output in Tasks 0-3)
| Item | Status |
|---|---|
| OS | Windows 11 Home, build 26300, 64-bit |
| RAM / free disk | 31.7 GB / 688.9 GB free on C: |
| Git | 2.53.0.windows.2; user.name and user.email set globally |
| JDK | Oracle JDK 25.0.1 LTS (java and javac 25.0.1) at C:\Program Files\Java\jdk-25; JAVA_HOME not set; newer 25.0.x patches exist |
| Maven | Not installed globally by design; the Maven Wrapper in backend/ downloaded Maven and built the project (verified Task 7) |
| Node / npm | v24.14.1 / 11.11.0 |
| Editor | VS Code 1.145.2 with Extension Pack for Java and Spring Boot Extension Pack installed (Task 6) |
| winget | v1.30.320 |
| GitHub CLI | 2.106.1, logged in as svikhyatha (HTTPS; scopes gist, read:org, repo, workflow) |
| Docker | Not installed (needed in Phase 1) |
| WSL | Not installed (needed for Docker Desktop on Windows 11 Home; Phase 1) |
| PostgreSQL / psql | Not installed |
| Virtualization | Hypervisor detected and virtualization-based security running; the firmware flag printed False, which is unreliable |

## Implemented features
None (no Redtrace features yet). Skeleton only: Spring Boot 4.1.3 on Java 25 in backend/ with Web, Actuator and Validation. Verified in Tasks 7-8: mvnw test passes (1 test) and /actuator/health returns UP.

## Repository
- GitHub: https://github.com/svikhyatha/redtrace (public)
- Local path: C:\Users\svikh\dev\redtrace
- Branch: main (first commit 61e12ed, pushed to origin/main)

## Build layout
Root Maven reactor (pom.xml, Maven Wrapper) builds github-client and harvester on Java 25 (verified Task 12). backend/ is still a standalone Spring Boot project with its own wrapper and is not part of the reactor yet. github-client has the core single-request GET (Task 13: headers, rate-limit parsing, error mapping, no redirects); Task 14 added pagination (Paginator, LinkHeader) and retry (RetryingRequester, RetryPolicy, Sleeper); Task 15 added WaitListener and WaitEvent, BudgetedRequester and ThrottlingRequester; Task 16 added LogDownloader, LogLocationPolicy, LogStatus, LogDownloadResult and GitHubPaths. Task 17 added SecretScanner to the harvester module (findings carry only kind, confidence and line; HIGH means quarantine). Task 18 added the harvester pipeline (ArtifactStore, RepoHarvester, HarvestOptions, HarvestSummary, Json and the command line in HarvesterMain): one repository per run, filesystem-as-state storage, resumable. Use new RetryingRequester(client::get, policy) to combine them. Not implemented: rerun-attempt collection (needed for flaky labels), repository selection, scheduling.

## Data
No datasets downloaded and no GitHub token created. Two unauthenticated pilot harvests: alibaba/druid (id 2700159) with 10 listed failed runs, of which 7 never ran (fork pull requests that expired after 30 days) and 3 ran and failed, and apache/accumulo (id 2524488) with 1 failed run. So 4 runs really failed, with 9 failed jobs, all in the Maven build step and all fork pull_request events. 0 logs (HTTP 403 without a token). 0.2 MB in C:\Users\svikh\redtrace-data. Harvester design is in docs/HARVESTER_DESIGN.md.

## Known issues
- JDK patch level is behind the latest 25.0.x.
- No LICENSE file yet.
- K-001: Mockito self-attaches a Java agent during tests and the JDK warns that dynamic agent loading will be disallowed in a future release. Fix the Maven test configuration later.

## Next actions
See docs/NEXT_STEPS.md.