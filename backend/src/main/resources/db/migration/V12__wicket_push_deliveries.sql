CREATE TABLE IF NOT EXISTS wicket_push_deliveries (
    match_id        text        NOT NULL,
    cycle           integer     NOT NULL,
    seq             bigint      NOT NULL,
    subscription_id uuid        NOT NULL REFERENCES push_subscriptions(id) ON DELETE CASCADE,
    status          text        NOT NULL,
    attempts        integer     NOT NULL DEFAULT 0,
    http_status     integer,
    last_error      text,
    next_retry_at   timestamptz NOT NULL DEFAULT now(),
    accepted_at     timestamptz,
    updated_at      timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (match_id, cycle, seq, subscription_id)
);

CREATE INDEX IF NOT EXISTS idx_wicket_push_deliveries_retry
    ON wicket_push_deliveries (status, next_retry_at);
