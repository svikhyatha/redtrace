# Next steps

## Current phase
Phase 0: environment and repository setup.

## Last completed
Task 15: wait listener, request budget and proactive throttling with 18 new tests (65 in github-client). Task 14: github-client retry, rate-limit waiting and pagination with 29 new tests (47 in github-client). Task 13: github-client core (single GET, headers, rate-limit parsing, error mapping, no redirects, secret-safe messages) with 17 stub-server tests passing. Task 12: Maven reactor with github-client and harvester modules created and verified on Java 25 (backend untouched). Task 11: harvester design, dataset license review and decisions D-012 to D-020 documented. Earlier, Task 8: Spring Boot skeleton verified (test passes, /actuator/health returns UP). Task 9: skeleton and docs committed. Earlier, Task 5: status docs updated after Task 4. Task 4 created the public repository and pushed the first commit (61e12ed) to origin/main; verified with git log, git ls-files and gh repo view.

## Immediate next task
Task 16: github-client log download. Follow the log redirect without sending the token to the blob host, enforce a size cap, never log or store the signed URL, and write atomically. Tested against the local stub server; no network access and no token. Then Task 17 (secret scanner and quarantine flag) and Task 18 (storage layout, manifest, deduplication, checkpoints), then the live pilot (needs approval).

## Pending (in order)
1. Harvester pipeline with stub-server tests, then the unauthenticated live pilot (needs approval). No token and no dataset download without approval.
2. Phase 1: WSL, Docker Desktop, PostgreSQL 18 in Docker, Flyway migrations, Testcontainers.
3. Create docs/ARCHITECTURE.md, docs/TESTING.md and a full risk register once there is content.
4. Choose a LICENSE.

## Blockers
None.

## Outstanding risks
- Scarce ground-truth labels: start labeling early.
- GitHub rate limits and expiring log links.
- Beginner pace on Spring Boot and React.
- Scope creep: keep the excluded list firm.