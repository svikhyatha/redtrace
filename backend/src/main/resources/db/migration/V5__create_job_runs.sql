-- Every finished GitHub job, passed or failed, for flaky-test detection (D-074). One row per job; a re-run
-- attempt is a new job with the same run_id and a higher run_attempt. failed_tests is NULL until the log of a
-- failed job has been read, and empty for a passed job. No log text is stored here.
CREATE TABLE job_runs (
    id            bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    job_id        bigint      NOT NULL UNIQUE,
    repo          text        NOT NULL,
    run_id        bigint      NOT NULL,
    run_attempt   int         NOT NULL,
    workflow_name text        NOT NULL,
    job_name      text        NOT NULL,
    head_sha      text        NOT NULL,
    conclusion    text        NOT NULL CHECK (conclusion IN ('success', 'failure')),
    failed_tests  text[],
    created_at    timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX job_runs_run_idx ON job_runs (repo, run_id, job_name);
