# Redtrace

[![CI](https://github.com/svikhyatha/redtrace/actions/workflows/ci.yml/badge.svg)](https://github.com/svikhyatha/redtrace/actions/workflows/ci.yml)

Redtrace reads the log of a failed GitHub Actions job, shows the lines that explain the failure, names the kind of failure, and groups failures that keep coming back. It is built for Java and Maven logs first.

![The recurring failures page, showing a network failure seen twice](docs/images/recurring-failures.png)

**Status:** the app works on a local machine. It was evaluated on two small held-out sets, each run once, and the results below are counts from those sets, not a claim about CI failures in general.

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

## Known limits

- It runs locally, for one user, without a login.
- A failure in one CI run counts once only if the run link was given. Logs without a link count every time.
- Failures are grouped only when their evidence lines match after removing things like timestamps and run ids. The same failure can end up in two groups, for example when a line number changes.
- Logs are limited to 1,000,000 characters, and lists to 100 rows.

## License

[MIT](LICENSE)
