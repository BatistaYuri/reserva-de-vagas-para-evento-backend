ALTER TABLE notifications
    ADD COLUMN locked_at TIMESTAMPTZ,
    ADD COLUMN sent_at TIMESTAMPTZ,
    ADD COLUMN last_error TEXT;
