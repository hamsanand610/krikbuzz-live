CREATE TABLE chat_messages (
    id uuid PRIMARY KEY,
    match_id text NOT NULL REFERENCES matches(id) ON DELETE CASCADE,
    account_id uuid NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
    display_name varchar(80) NOT NULL,
    text varchar(500) NOT NULL CHECK (length(trim(text)) > 0),
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX chat_by_match_time ON chat_messages(match_id, created_at DESC);
