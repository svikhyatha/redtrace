-- A queued GitHub job is either a failed job to analyze or a passed re-run to check for flaky tests (D-074).
ALTER TABLE github_jobs
    ADD COLUMN kind text NOT NULL DEFAULT 'analyze' CHECK (kind IN ('analyze', 'flaky'));
