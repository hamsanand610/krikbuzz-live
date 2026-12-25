ALTER TABLE delivery_commentary
    ADD COLUMN IF NOT EXISTS next_retry_at timestamptz NOT NULL DEFAULT now(),
    ADD COLUMN IF NOT EXISTS last_error text;

CREATE INDEX IF NOT EXISTS commentary_retry_ready
    ON delivery_commentary(status, next_retry_at)
    WHERE status IN ('PENDING', 'FAILED');
