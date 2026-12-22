-- Set for analyses made by the GitHub App: the repository and the job the log came from.
-- The unique index stores one GitHub job once. Pasted logs leave both columns empty (NULLs never clash).
ALTER TABLE analyses ADD COLUMN github_repo text;
ALTER TABLE analyses ADD COLUMN github_job_id bigint;
CREATE UNIQUE INDEX analyses_github_job_id_idx ON analyses (github_job_id);
