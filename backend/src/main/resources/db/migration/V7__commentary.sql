CREATE TABLE delivery_commentary (
    match_id text NOT NULL REFERENCES matches(id) ON DELETE CASCADE,
    seq bigint NOT NULL,
    status varchar(16) NOT NULL CHECK (status IN ('PENDING', 'READY', 'FAILED')),
    attempts integer NOT NULL DEFAULT 0,
    commentary text,
    provider text,
    updated_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (match_id, seq)
);

CREATE INDEX commentary_pending ON delivery_commentary(status, updated_at) WHERE status = 'PENDING';
