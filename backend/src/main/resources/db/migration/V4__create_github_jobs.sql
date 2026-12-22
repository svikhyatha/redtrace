-- Queue of failed GitHub jobs to analyze (D-070). The webhook adds a row; a worker takes rows with
-- FOR UPDATE SKIP LOCKED. One row per GitHub job. No log text is stored here.
CREATE TABLE github_jobs (
    id              bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    job_id          bigint      NOT NULL UNIQUE,
    installation_id bigint      NOT NULL,
    repo            text        NOT NULL,
    run_id          bigint      NOT NULL,
    head_sha        text        NOT NULL,
    status          text        NOT NULL DEFAULT 'queued' CHECK (status IN ('queued', 'running', 'done', 'failed')),
    attempts        int         NOT NULL DEFAULT 0,
    next_attempt_at timestamptz NOT NULL DEFAULT now(),
    locked_until    timestamptz,
    last_error      text,
    created_at      timestamptz NOT NULL DEFAULT now(),
    updated_at      timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX github_jobs_ready_idx ON github_jobs (status, next_attempt_at);
