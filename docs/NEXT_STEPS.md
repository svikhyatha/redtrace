# Next steps

## Current phase
Phase 0: environment and repository setup.

## Last completed
Task 11: harvester design, dataset license review and decisions D-012 to D-020 documented. Earlier, Task 8: Spring Boot skeleton verified (test passes, /actuator/health returns UP). Task 9: skeleton and docs committed. Earlier, Task 5: status docs updated after Task 4. Task 4 created the public repository and pushed the first commit (61e12ed) to origin/main; verified with git log, git ls-files and gh repo view.

## Immediate next task
Task 12: create the root Maven reactor with empty github-client and harvester modules on Java 25 (backend stays untouched), verify that mvnw builds, and commit.

## Pending (in order)
1. Harvester tasks from Task 13: github-client core with stub-server tests, then the harvester pipeline, then the unauthenticated live pilot (needs approval). No token and no dataset download without approval.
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