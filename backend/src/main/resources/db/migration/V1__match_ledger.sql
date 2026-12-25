CREATE TABLE teams (
    id text PRIMARY KEY,
    name text NOT NULL UNIQUE
);
CREATE TABLE players (
    id text PRIMARY KEY,
    name text NOT NULL,
    role text NOT NULL
);
CREATE TABLE matches (
    id text PRIMARY KEY,
    overs integer NOT NULL CHECK (overs BETWEEN 1 AND 50),
    last_seq bigint NOT NULL DEFAULT 0 CHECK (last_seq >= 0)
);
CREATE TABLE match_cycles (
    match_id text REFERENCES matches,
    cycle integer CHECK (cycle > 0),
    PRIMARY KEY (match_id, cycle)
);
CREATE TABLE innings (
    match_id text,
    cycle integer,
    number integer CHECK (number IN (1, 2)),
    team text NOT NULL REFERENCES teams,
    PRIMARY KEY (match_id, cycle, number),
    UNIQUE (match_id, cycle, team),
    FOREIGN KEY (match_id, cycle) REFERENCES match_cycles
);
CREATE TABLE playing_xi (
    match_id text,
    cycle integer,
    team text,
    position integer CHECK (position BETWEEN 1 AND 11),
    player text NOT NULL REFERENCES players,
    PRIMARY KEY (match_id, cycle, team, position),
    UNIQUE (match_id, cycle, player),
    FOREIGN KEY (match_id, cycle, team) REFERENCES innings(match_id, cycle, team)
);
CREATE TABLE deliveries (
    match_id text,
    seq bigint CHECK (seq > 0),
    event_id uuid NOT NULL,
    cycle integer NOT NULL,
    innings_no integer NOT NULL,
    striker text NOT NULL,
    partner text NOT NULL,
    bowler text NOT NULL,
    bat integer NOT NULL CHECK (bat IN (0,1,2,3,4,6)),
    extra text NOT NULL CHECK (extra IN ('NONE','WIDE','NO_BALL','BYE','LEG_BYE','NO_BALL_BYE','NO_BALL_LEG_BYE')),
    additional integer NOT NULL CHECK (additional BETWEEN 0 AND 4),
    dismissal text CHECK (dismissal IN ('BOWLED','CAUGHT','LBW')),
    recorded_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    PRIMARY KEY (match_id, seq),
    UNIQUE (match_id, event_id),
    FOREIGN KEY (match_id, cycle, innings_no) REFERENCES innings,
    FOREIGN KEY (match_id, cycle, striker) REFERENCES playing_xi(match_id, cycle, player),
    FOREIGN KEY (match_id, cycle, partner) REFERENCES playing_xi(match_id, cycle, player),
    FOREIGN KEY (match_id, cycle, bowler) REFERENCES playing_xi(match_id, cycle, player),
    CHECK (striker <> partner AND bowler NOT IN (striker, partner)),
    CHECK (bat = 0 OR extra IN ('NONE','NO_BALL')),
    CHECK (CASE WHEN extra IN ('NONE','NO_BALL') THEN additional = 0
                WHEN extra = 'WIDE' THEN true ELSE additional > 0 END),
    CHECK (dismissal IS NULL OR (bat = 0 AND extra = 'NONE'))
);
CREATE INDEX deliveries_cycle_order ON deliveries(match_id, cycle, seq);

-- Scorecards are projections of the immutable ledger.
CREATE VIEW batting_statistics AS
SELECT match_id, cycle, innings_no, striker AS player, sum(bat) AS runs,
       count(*) FILTER (WHERE extra <> 'WIDE') AS balls,
       count(*) FILTER (WHERE bat = 4) AS fours,
       count(*) FILTER (WHERE bat = 6) AS sixes
FROM deliveries GROUP BY match_id, cycle, innings_no, striker;

CREATE VIEW bowling_statistics AS
SELECT match_id, cycle, innings_no, bowler AS player,
       count(*) FILTER (WHERE extra IN ('NONE','BYE','LEG_BYE')) AS balls,
       sum(bat + CASE WHEN extra = 'WIDE' THEN 1 + additional
                      WHEN extra LIKE 'NO_BALL%' THEN 1 ELSE 0 END) AS conceded,
       count(dismissal) AS wickets
FROM deliveries GROUP BY match_id, cycle, innings_no, bowler;

CREATE VIEW wickets AS
SELECT match_id, cycle, innings_no, seq, striker AS dismissed, bowler, dismissal
FROM deliveries WHERE dismissal IS NOT NULL;
