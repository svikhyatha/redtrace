# Redtrace

[![CI](https://github.com/svikhyatha/redtrace/actions/workflows/ci.yml/badge.svg)](https://github.com/svikhyatha/redtrace/actions/workflows/ci.yml)

Redtrace reads the log of a failed GitHub Actions job, shows the lines that explain the failure, names the kind of failure, and groups failures that keep coming back. It is built for Java and Maven logs first. You can paste a log, or install it as a GitHub App: then every failed job is analyzed on its own and the result appears on the commit as a check.

![The recurring failures page, showing a network failure seen twice](docs/images/recurring-failures.png)

**Live:** https://redtrace-mml5.onrender.com (free hosting; if nobody used it for a while, the first page can take about a minute).

**Status:** deployed, and the GitHub App runs on a real repository: a failed job gets a Redtrace check run about 10 seconds later. It was evaluated on two small held-out sets, each run once, and the results below are counts from those sets, not a claim about CI failures in general.

## What it does

You paste a log or choose a log file. Redtrace then:

1. cleans the log and finds the step that failed,
2. picks at most 5 evidence lines from that step,
3. assigns one failure class using fixed rules,
4. computes a fingerprint from the evidence lines, so the same failure gets the same fingerprint next time,
5. stores the result. The log itself is not stored, because logs can contain secrets.

| Class | Meaning |
|---|---|
| `CODE_REGRESSION` | a test or the compilation failed |
| `STATIC_ANALYSIS` | a lint, style or format check failed |
| `DEPENDENCY_RESOLUTION` | a dependency, version or repository is missing |
| `INFRA_NETWORK` | a temporary download or network failure |
| `CONFIG_WORKFLOW` | the workflow or build is configured wrongly |
| `UNKNOWN` | no rule matched; the last lines before the failure are shown |

There is no machine learning and no LLM. Every answer comes from a rule you can read, and is shown with the log lines behind it.

## How it is built

| Folder | Content |
|---|---|
| `analyzer` | plain Java library: log cleaning, rules, fingerprint, baselines, evaluation |
| `backend` | Spring Boot, with PostgreSQL through Flyway and plain SQL |
| `frontend` | React and TypeScript, built with Vite |
| `eval` | evaluation manifests and the frozen keyword baseline |
| `github-client`, `harvester` | earlier data collection tools, not used by the app |

| Endpoint | Purpose |
|---|---|
| `POST /analyses` | analyze `{"log": "...", "runUrl": "..."}` and store the result; `runUrl` is an optional link to the GitHub run |
| `GET /analyses` | the newest 100 analyses |
| `GET /analyses/{id}` | one analysis |
| `GET /groups` | analyses grouped by fingerprint, largest group first |
| `GET /flaky` | flaky tests and consistent failures, optionally for one repository with `?repo=owner/name` (see [Flaky tests](#flaky-tests)) |
| `GET /job-runs` | the newest 100 finished GitHub jobs Redtrace recorded, also with `?repo=` |
| `POST /github/webhook` | GitHub App webhooks (see below); off unless the App is configured |

The reasons behind the design are in [docs/DECISIONS.md](docs/DECISIONS.md).

## Run it

You need Java 25, Node 24 and PostgreSQL 19. Maven comes with the repository. The commands are for Windows PowerShell.

Create the database once. `psql` is in the `bin` folder of PostgreSQL, which must be on your `PATH`. `\password` asks for a new password for the `redtrace` user:

```powershell
psql -U postgres -h localhost -c "CREATE ROLE redtrace LOGIN;"
psql -U postgres -h localhost -c "\password redtrace"
psql -U postgres -h localhost -c "CREATE DATABASE redtrace OWNER redtrace;"
```

Build the pages, then the jar:

```powershell
cd frontend
npm install
npm run build
cd ..
.\mvnw.cmd -B -q -pl backend -am package -DskipTests
```

Start it. The first line asks for the `redtrace` password without showing it:

```powershell
$env:REDTRACE_DB_PASSWORD = [Net.NetworkCredential]::new('', (Read-Host 'redtrace password' -AsSecureString)).Password
java -jar backend\target\redtrace-backend-0.0.1-SNAPSHOT.jar
```

Open http://localhost:8080, click one of the example buttons and then **Analyze**. The examples are made up for trying the app and are not part of the evaluation.

### Or with Docker

Copy `.env.example` to `.env`, set `REDTRACE_DB_PASSWORD`, then `docker compose up --build`. This starts PostgreSQL and Redtrace on http://localhost:8080. `.env` is ignored by git.

## GitHub App

With the GitHub App installed on a repository, nobody needs to paste a log:

1. A job fails. GitHub sends a `workflow_job` webhook to `POST /github/webhook`.
2. Redtrace checks the `X-Hub-Signature-256` header (HMAC-SHA256 of the raw body with the webhook secret) and refuses anything unsigned, wrongly signed or larger than 1 MB. Jobs that completed with `failure` are analyzed. Jobs that passed are only recorded, for [flaky-test detection](#flaky-tests); every other event is answered and ignored.
3. The job goes into a queue, a PostgreSQL table, and the webhook is answered at once (`202 QUEUED`, or `200 ALREADY_QUEUED` for a job that is there already). A worker takes due jobs with `FOR UPDATE SKIP LOCKED`, so several copies of the app never take the same job. It reads the queue only when a job was just queued, when a retry is due, or every 15 minutes, so a hosted database can sleep when nothing happens. A failed try is repeated after 30 seconds, then 1, 2 and 4 minutes; after 5 tries the job is marked failed.
4. The worker signs a short JWT with the App's private key, exchanges it for an installation token (kept in memory, at most one hour), and downloads that job's log. The token is not sent to the download link GitHub redirects to.
5. It analyzes the log with the same rules as the paste page and stores the result with the repository and job id. A job is stored once; a retry reuses the stored analysis instead of downloading the log again.
6. It adds a check run called **Redtrace** to the commit, with the failure class as title and the evidence lines in the summary. Its conclusion is always `neutral`, so Redtrace never adds a second red mark.

The App needs three repository permissions: Actions read, Checks read and write, Metadata read. It subscribes to the **Workflow job** event. Its settings come only from environment variables; without them the endpoint answers 404 and the rest of the app works as before:

| Variable | Content |
|---|---|
| `REDTRACE_GITHUB_APP_ID` | the App ID |
| `REDTRACE_GITHUB_APP_PRIVATE_KEY` | the private key in PEM form; line breaks may be written as `\n` |
| `REDTRACE_GITHUB_WEBHOOK_SECRET` | the webhook secret |

The live App sends its webhooks to `https://redtrace-mml5.onrender.com/github/webhook`. On a local machine GitHub cannot reach `localhost`, so a relay forwards the webhooks: `npx smee-client --url <your smee.io channel> --target http://localhost:8080/github/webhook`, with the channel as the App's webhook URL.

## Flaky tests

Redtrace records every finished job, passed or failed, with its attempt number and the failed test names read from the Maven Surefire lines. A test is **flaky** when it failed in one attempt and a later attempt of the same job, in the same run on the same commit, passed. Only test failures count: a job that failed in a network or setup step has no failed tests. A timeout inside a test is a test failure.

- When a re-run passes, Redtrace posts a second neutral check run, **Redtrace flaky tests**, for example: "`CalcTest.adds` failed 2 times, passed on re-run".
- When a job fails on a test that was flaky before, its check run starts with: "This test has been flaky before. A re-run may help, but this could still be a real bug."
- The **Flaky tests** page (`#/flaky`, `GET /flaky`) lists flaky tests with "failed N times, passed on re-run", and consistent failures (failed every attempt of a re-run job that never passed) separately. N counts only failures followed by a pass in the same run.
- Nothing is stored as a flag: the page and the check runs compute it from the recorded jobs, so a late or repeated webhook cannot make it wrong.

Evaluated once on 18 cases in the test repository, with the expected answers committed first: easy cases precision 3 of 3 and recall 3 of 3, hard cases precision 7 of 7 and recall 7 of 8 (6 of 7 and 6 of 8 on a strict reading of the written name rule, see the correction in the results). The miss was planned: a flaky test next to a test that always fails, so the job never passes. Test names were read correctly in 24 of 24 failed attempts. The flakiness was simulated and the set is small; details, every miss and the limits are in [eval/flaky/RESULTS.md](eval/flaky/RESULTS.md).

## Tests

```powershell
.\mvnw.cmd -B -pl backend -am test
cd frontend
npm test
```

Neither command needs a database. The Java tests that run real SQL are skipped unless `REDTRACE_DB_TEST` is `true`, `REDTRACE_DB_PASSWORD` is set and PostgreSQL is running. GitHub Actions runs all tests on every push, with a temporary PostgreSQL 19.

## Evaluation

The analyzer is compared with simple baselines, including a keyword list that was frozen before the analyzer rules were written.

- **Set A:** 11 real failed jobs from public repositories, labeled by hand by one person. Used during development.
- **Set B:** 20 faults injected on purpose into a small repository, giving 30 runs. Half of the faults were used for development. The other half was held out and run once, after the first rules (A1) were frozen.
- **Set C:** 10 new faults, mostly network and configuration failures, because A1 was weak there. Held out and run once, after the improved rules (A2) were frozen.

Results are reported as counts, the sets are never added together, and the limits are written next to the numbers. All sets are small, and the author labeled the first and created the others, so they cannot show how Redtrace does on CI failures in general. The method is in [docs/EVALUATION.md](docs/EVALUATION.md).

**First version, A1, on the held-out half of Set B** (15 jobs from 10 faults, 2026-12-21):

| | Right class | Right evidence line |
|---|---|---|
| Keyword baseline | 9 of 15 | 0 of 15 |
| Redtrace A1 | 10 of 15 | 11 of 15 |

- On the class, A1 is ahead by one job only. That is too small to call it better than a keyword list.
- On the evidence it is clearly ahead on this set. Part of the reason is that it may show up to 5 lines and the baseline shows 1.
- It recognized none of the 3 network failures and 1 of the 3 configuration failures.

**Improved version, A2, on Set C** (10 jobs from 10 faults, 2026-12-21). This is the version in the app:

| | Right class | Right evidence line |
|---|---|---|
| Keyword baseline | 1 of 10 | 2 of 10 |
| Redtrace A1 | 1 of 10 | 8 of 10 |
| Redtrace A2 | 5 of 10 | 9 of 10 |

- A2 recognized 3 of the 4 network failures and 1 of the 4 configuration failures.
- The 4 jobs it gained are the 4 that were expected before the run. The author of the rules also wrote the faults, so this does not show how A2 does on wordings nobody thought of.
- It gave one wrong class: a failed test whose message contains "503 Service Unavailable" was called a network failure. The other 4 mistakes were `UNKNOWN`.

All numbers, every mistake and the limits are in [docs/RESULTS.md](docs/RESULTS.md).

## Deployment

- **Host:** Render's free plan runs the Docker image from the Dockerfile, with HTTPS. The database is Neon's free PostgreSQL. Both are in Singapore.
- **Deploy:** every push to main runs CI (tests, then the image job). Render deploys once the job `build` has passed.
- **Settings:** the database login and the App's key and secret are entered in Render's environment settings, never in the repository. `REDTRACE_HEALTH_DB=false` keeps health checks away from the database, so Neon can sleep.
- **Keep awake:** Render stops a free app after 15 minutes without requests. A free UptimeRobot monitor opens the health page every 5 minutes, so webhooks are answered in time. (A scheduled GitHub Actions ping was tried first and never ran.)

## Known limits

- There is no login: every analysis is visible to anyone who opens the site.
- Free hosting: if the uptime monitor stops, the first request after 15 quiet minutes waits about a minute for the app to start.
- If a try stops after the check run was posted but before the job was marked done, the retry posts a second check run.
- A log longer than the limit keeps only its end, where the failure usually is.
- A failure in one CI run counts once only if the run link was given. Logs without a link count every time.
- Failures are grouped only when their evidence lines match after removing things like timestamps and run ids. The same failure can end up in two groups, for example when a line number changes.
- Logs are limited to 1,000,000 characters, and lists to 100 rows. `POST /analyses` is limited to 20 a minute per address and 200 a minute in total.

## Future scope

Not built. Each one would need its own tests, and the analyzer ones their own held-out set.

1. Flaky-test detection: built on 2026-12-24, see [Flaky tests](#flaky-tests). Still open: real flaky tests from other repositories, and Gradle.
2. GitHub login, a dashboard per repository, and failure trends over time.
3. A3 rules for the configuration failures A2 still misses and for Java-version failures, tested on a new held-out set. (A2 already has the network, DNS and timeout rules.)
4. An optional LLM fallback, only for UNKNOWN results, scored on the existing sets against the rules alone.
5. Gradle support: a failing-step and evidence parser for Gradle output, with its own labeled cases.

## License

[MIT](LICENSE)
