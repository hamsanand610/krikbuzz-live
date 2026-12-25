ALTER TABLE matches ADD COLUMN next_delivery_at timestamptz NOT NULL DEFAULT now();
