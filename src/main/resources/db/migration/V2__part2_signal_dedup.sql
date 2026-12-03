-- Part 2 migration: add client_event_id for per-signal idempotency and duplicate protection

ALTER TABLE signals
    ADD COLUMN IF NOT EXISTS client_event_id VARCHAR(100);

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'uk_signals_session_client_event'
    ) THEN
        ALTER TABLE signals
            ADD CONSTRAINT uk_signals_session_client_event UNIQUE (session_id, client_event_id);
    END IF;
END $$;
