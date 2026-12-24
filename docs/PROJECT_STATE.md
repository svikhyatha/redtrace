# Project state

Last updated: 2026-12-24 (flaky-test detection done, D-074, D-075)

## Summary
Redtrace reads the log of a failed GitHub Actions job (Java/Maven), shows the evidence lines, names the failure class, fingerprints it and groups repeats. It is live at https://redtrace-mml5.onrender.com and runs as a GitHub App on svikhyatha/redtrace-setb. The MVP was finished on 2026-12-21; the three phases of D-068 (GitHub App, queue, deployment) and flaky-test detection (D-074) were finished on 2026-12-24. Feature work then stopped. The only open evaluation step is the owner's blind re-label of Set A.

## Environment (development laptop)
| Item | Status |
|---|---|
| OS | Windows 11 Home, build 26300, 64-bit, PowerShell 5.1 |
| Git | 2.53.0.windows.2; user.name and user.email set globally |
| JDK | Oracle JDK 25.0.1 LTS at C:\Program Files\Java\jdk-25; JAVA_HOME not set |
| Maven | Not installed; the Maven Wrapper (mvnw.cmd at the repository root) is used |
| Node / npm | v24.14.1 / 11.11.0 |
| PostgreSQL | 19, service postgresql-x64-19, localhost:5432, role and database redtrace. psql in C:\Program Files\PostgreSQL\19\bin |
| Docker | Not installed. The image is built and tested in CI (job image) and built by Render |
| GitHub CLI | Installed and logged in, but not used for this project (it holds a stored token, see the token rule in D-068) |
| Editor | VS Code with the Java and Spring Boot extension packs |

## Implemented features
- analyzer: log cleaning, failing step, evidence lines, classification, fingerprint, baselines and evaluation harness. A0 (CLI), A1 (frozen at 4e55e4b, held-out Set B run once, Run 7) and A2 (frozen at 17b9179, held-out Set C run once, Run 9). The app uses A2 (D-066).
- backend: Spring Boot 4.1.3 on Java 25, PostgreSQL through Flyway (V1 analyses, V2 run link, V3 GitHub job, V4 job queue) and JdbcClient. POST /analyses (rate limited, D-071), GET /analyses, GET /analyses/{id}, GET /groups, /actuator/health. A wrong REDTRACE_DB_URL stops the start with a plain message.
- GitHub App (D-068, D-069): POST /github/webhook checks the HMAC signature and queues failed workflow_job events. App id 6349383, name redtrace-svikhyatha, installed only on svikhyatha/redtrace-setb. Its webhook URL is the live site.
- Job queue (D-070, D-072): table github_jobs, worker with FOR UPDATE SKIP LOCKED, 5 tries with backoff, one row per job. The worker reads the database only when a job was queued, a retry is due, or every 15 minutes.
- Check run: neutral, named Redtrace, class as title, evidence in the summary. A known-flaky note comes first when a failed test was flaky before.
- Flaky tests (D-074, D-075): every finished job is recorded in job_runs (V5) with attempt and failed test names (analyzer tests/FailedTests). GET /flaky and the #/flaky page list flaky tests and consistent failures; a passed re-run gets a "Redtrace flaky tests" check run (queue kind flaky, V6). GET /job-runs shows the newest 100 recorded jobs. Evaluated once: eval/flaky/RESULTS.md.
- frontend: React 19 + TypeScript + Vite, served from the jar: submit page (paste, file, examples, 10 newest), recurring failures page, analysis detail page.
- Docker (D-071): three-stage Dockerfile, docker-compose.yml with postgres:19, .env.example.
- CI: .github/workflows/ci.yml, job build (lint, all tests including SQL tests on PostgreSQL 19, jar smoke test) and job image (compose up, pages, analysis, rate limit, webhook off, non-root user).
- Tests: analyzer 207, backend 126 (26 need a database), github-client 101, harvester 51, frontend 14.

## Deployment (D-073)
- Render free web service, Docker, Singapore, HTTPS. Deploys when the CI job build has passed on main (it does not wait for the job image).
- Neon free PostgreSQL, Singapore.
- Settings live only in Render's environment page: REDTRACE_DB_URL, REDTRACE_DB_USER, REDTRACE_DB_PASSWORD, REDTRACE_FORWARD_HEADERS=native, REDTRACE_HEALTH_DB=false, the three REDTRACE_GITHUB_* values.
- Checked live on 2026-12-24: health, pages, database read, unsigned webhook refused, a real failed job got a check run about 10 seconds later.

## Repository
- GitHub: https://github.com/svikhyatha/redtrace (public), branch main.
- Fault repository: https://github.com/svikhyatha/redtrace-setb (branches case/k01 to case/k40 for the sets, case/live1 to case/live4 for the live demo, case/flaky-* for the flaky-test evaluation).

## Data
Outside git in a private data folder, redtrace-data (about 21 MB): Set A fixtures (11 real hand-labeled jobs), Set B logs (30 jobs, setb), Set C logs (10 jobs, setc), the Set A re-label pack (relabel) with its sealed key, run reports run1 to run9, and the flaky-test report, and the history backup bundle from 2026-12-20. No external datasets and no personal access token. Results are in docs/RESULTS.md as counts.

## Known issues
- JDK patch level is behind the latest 25.0.x.
- K-001: Mockito self-attaches a Java agent during tests and the JDK warns that dynamic agent loading will be disallowed in a future release.
- Free hosting: a free UptimeRobot monitor (owner's account) opens /actuator/health every 5 minutes; if it stops, the first request waits about a minute.
- Render deploys after the CI job build passes, without waiting for the job image.
- redtrace-setb main has the helper workflow rerun-flaky.yml (re-runs failed ci jobs on case/flaky-* branches, built-in token only).

## Next actions
1. Owner: blind re-label of Set A (steps in redtrace-data\relabel\STEPS.txt), then compare with the key, counts only.
2. Flaky-test detection: done 2026-12-24 (D-075). No further features without the owner's approval.
3. Future scope list: README and docs/ROADMAP.md section 8.
