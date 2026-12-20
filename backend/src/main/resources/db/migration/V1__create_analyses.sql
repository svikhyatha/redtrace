-- One row per analyzed log. The log text itself is not stored.
CREATE TABLE analyses (
    id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    created_at    timestamptz NOT NULL DEFAULT now(),
    failure_class text        NOT NULL,
    also_matched  text[]      NOT NULL,
    evidence      text[]      NOT NULL,
    fingerprint   text,
    failing_step  text
);

CREATE INDEX analyses_fingerprint_idx ON analyses (fingerprint);
