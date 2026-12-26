CREATE TABLE IF NOT EXISTS innings_summaries (
    match_id        text        NOT NULL REFERENCES matches(id) ON DELETE CASCADE,
    cycle           integer     NOT NULL,
    innings_no      integer     NOT NULL CHECK (innings_no IN (1, 2)),
    status          text        NOT NULL CHECK (status IN ('PENDING', 'READY', 'FAILED')),
    team_name       text        NOT NULL,
    score_text      text        NOT NULL,
    overs_text      text        NOT NULL,
    highlights_json text,
    provider        text,
    attempts        integer     NOT NULL DEFAULT 0,
    last_error      text,
    next_retry_at   timestamptz NOT NULL DEFAULT now(),
    updated_at      timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (match_id, cycle, innings_no)
);

CREATE INDEX IF NOT EXISTS innings_summaries_retry
    ON innings_summaries(status, next_retry_at)
    WHERE status IN ('PENDING', 'FAILED');
