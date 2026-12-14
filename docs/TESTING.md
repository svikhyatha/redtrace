# Testing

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
- T-002 to T-004 were run by hand. Turn them into automated tests.
- K-001: Mockito self-attaching agent warning in test output. No test failure.
## Planned: harvester pilot criteria
Stage 1 stub-server tests and the Stage 2 live unauthenticated pilot are defined in docs/HARVESTER_DESIGN.md section 9. Results will be added to the test log above.
## Reactor smoke tests (Task 12)
| ID | Test case | Expected | Actual | Status |
|---|---|---|---|---|
| T-005 | github-client JavaVersionTest: JVM is Java 25 or newer | Pass | Tests run: 1, Failures: 0 (Task 12) | Pass |
| T-006 | harvester HarvesterMainTest: banner names the tool; JVM is Java 25 or newer | Pass | Tests run: 2, Failures: 0 (Task 12) | Pass |