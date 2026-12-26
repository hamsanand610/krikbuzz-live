CREATE TABLE IF NOT EXISTS push_subscriptions (
    id          uuid        PRIMARY KEY,
    endpoint    text        NOT NULL UNIQUE,
    p256dh      text        NOT NULL,
    auth        text        NOT NULL,
    match_id    text        NOT NULL DEFAULT 'demo',
    created_at  timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS wicket_push_log (
    match_id    text        NOT NULL,
    cycle       integer     NOT NULL,
    seq         bigint      NOT NULL,
    sent_at     timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (match_id, cycle, seq)
);
