-- The GitHub Actions run a log came from, if it was given. One run counts once per failure.
ALTER TABLE analyses ADD COLUMN run_url text;
