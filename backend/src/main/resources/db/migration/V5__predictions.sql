CREATE TABLE predictions (
    id uuid PRIMARY KEY,
    match_id text NOT NULL REFERENCES matches(id) ON DELETE CASCADE,
    cycle integer NOT NULL,
    innings_no integer NOT NULL CHECK (innings_no IN (1, 2)),
    over_no integer NOT NULL CHECK (over_no >= 1),
    account_id uuid NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
    bucket varchar(4) NOT NULL CHECK (bucket IN ('0-5', '6-10', '11+')),
    actual_runs integer,
    points integer,
    created_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (match_id, cycle, innings_no, over_no, account_id)
);

CREATE INDEX predictions_match_cycle ON predictions(match_id, cycle, innings_no, over_no);
CREATE INDEX predictions_leaderboard ON predictions(match_id, cycle, account_id);
