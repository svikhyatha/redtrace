# Next steps

## Current phase
Data collection. Task 18 (lean storage pipeline and command line) and the unauthenticated pilot are done.

## Last completed
Task 18 and the pilot on alibaba/druid (13 requests, no token): 10 failed runs and 10 job lists stored (0.2 MB), 0 logs because the log endpoint returned HTTP 403 without a token. Tests: github-client 96, harvester 48, BUILD SUCCESS.

## Immediate next steps
1. Decision for the user: create a read-only fine-grained token (Public repositories read-only, no other permissions, 30 day expiry, kept only in an environment variable)? Nothing is created yet.
2. Optional, inside the approved pilot budget: a second unauthenticated run (at most 25 requests) to find out which failed runs still have job lists (the age boundary).
3. First real harvest of one repository with logs. Then look at real log sizes, the secret scan on real logs and the failure types.
4. Then the first 20 hand labels and the first baseline result.

## Open questions
- Why do older failed runs (about 40 to 57 days) return no jobs? This decides the harvest cadence.
- Does a fine-grained public read-only token allow downloading Actions logs?

## Not started
Rerun-attempt collection for flaky labels, repository selection, scheduling, database work, backend features, frontend.

## Risks
- Job and log data may expire sooner than 90 days (unconfirmed).
- Scarce ground-truth labels: start labeling as soon as logs exist.
- Beginner pace on Spring Boot and React.