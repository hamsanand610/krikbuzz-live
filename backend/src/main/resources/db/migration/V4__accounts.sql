CREATE TABLE accounts (
    id uuid PRIMARY KEY,
    email varchar(254) NOT NULL UNIQUE CHECK (email = lower(email)),
    display_name varchar(80) NOT NULL CHECK (length(trim(display_name)) > 0),
    password_hash varchar(60) NOT NULL,
    role varchar(5) NOT NULL DEFAULT 'FAN' CHECK (role IN ('FAN','ADMIN')),
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE access_sessions (
    id uuid PRIMARY KEY,
    account_id uuid NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
    expires_at timestamptz NOT NULL
);
CREATE INDEX sessions_by_account ON access_sessions(account_id);
CREATE INDEX sessions_by_expiry ON access_sessions(expires_at);
