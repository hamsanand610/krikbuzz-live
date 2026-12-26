ALTER TABLE innings_summaries
    ADD COLUMN IF NOT EXISTS narrative text;

ALTER TABLE innings_summaries
    DROP CONSTRAINT IF EXISTS innings_summaries_status_check;

UPDATE innings_summaries
SET status = CASE WHEN provider = 'verified' THEN 'VERIFIED_FALLBACK' ELSE 'AI_READY' END
WHERE status = 'READY';

UPDATE innings_summaries
SET status = 'RETRY_PENDING'
WHERE status IN ('PENDING', 'FAILED');

ALTER TABLE innings_summaries
    ADD CONSTRAINT innings_summaries_status_check
        CHECK (status IN ('PENDING_AI', 'RETRY_PENDING', 'AI_READY', 'VERIFIED_FALLBACK'));
