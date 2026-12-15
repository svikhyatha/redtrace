# Next steps

## Current phase
Data collection. Task 18 (lean storage pipeline and command line) and the unauthenticated pilot are done.

## Last completed
Task 18 and the pilot on alibaba/druid (13 requests, no token): 10 failed runs and 10 job lists stored (0.2 MB), 0 logs because the log endpoint returned HTTP 403 without a token. Tests: github-client 96, harvester 48, BUILD SUCCESS.

## Immediate next steps
1. Decision for the user: how to get logs. Options with evidence are in the report of 2026-12-15 (a classic token with no scopes and a 30 day expiry is the only candidate the docs support, unverified for logs; a fine-grained token probably cannot work for repositories you do not own; or continue without logs). No token created or requested.
2. Cancelled: an age-boundary probe on one repository cannot locate the boundary (druid has no failures between 4 and 39 days old).
3. First real harvest of one repository with logs. Then look at real log sizes, the secret scan on real logs and the failure types.
4. Then the first 20 hand labels and the first baseline result.

## Open questions
- Resolved (D-040): the older runs with no jobs never ran. Open now: how common are never-ran runs, push or default-branch failures and reruns across repos? Partly answered by the rerun probes (D-042); the real-rerun rate and never-ran runs beyond druid remain unmeasured. Pilot budget: 38 of 40 used, 2 in reserve.
- Can any token type download job logs of someone else's public repository? No source confirms it; only a single test can.

## Not started
Rerun-attempt collection for flaky labels, repository selection, scheduling, database work, backend features, frontend.

## Risks
- Job and log data may expire sooner than 90 days (unconfirmed).
- Scarce ground-truth labels: start labeling as soon as logs exist.
- Beginner pace on Spring Boot and React.