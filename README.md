# Redtrace

Evidence-based CI failure triage for GitHub Actions, plus an open benchmark.

**Status: pre-alpha. Nothing is implemented yet.** This repository currently contains planning and project documentation only.

## Problem

When a CI run fails, developers work out by hand whether it is a flaky test or a real regression, whether the failure has been seen before, and which commit most likely caused it.

## Planned scope (MVP)

- GitHub Actions only; Java (Maven/Surefire) repositories first; public repositories only
- Failure fingerprinting: group recurring failures
- Flaky-test detection from run history (facts from reruns are kept separate from estimates)
- Suspect-commit ranking for a failed run
- Evidence view: every conclusion links to log lines, test results or file changes
- No LLM in the MVP

## Redtrace-Bench (planned)

A reproducible benchmark of failed GitHub Actions runs from public Java repositories. Labels record where they came from, and the tool is evaluated against simple baselines (for example, blaming the newest commit). Results will be published only after they are measured.

## Tech stack (planned; versions verified at setup time)

Java 25, Spring Boot 4.1.3, PostgreSQL 18, React + TypeScript (Vite). Modular monolith with a Postgres-backed job queue. No Kafka or Redis unless measurements justify them.

## Running the backend skeleton (Windows)

    cd backend
    .\mvnw.cmd test

## Documentation

See the docs folder: PROJECT_CONTEXT, PROJECT_STATE, NEXT_STEPS, DECISIONS and DEVELOPMENT_LOG.

## License

Not yet chosen.