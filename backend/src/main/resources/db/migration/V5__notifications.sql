-- Step 3.3: in-app notifications. The table notification came with V1; it now also remembers which request
-- the message is about and when the reader opened it.
ALTER TABLE notification
    ADD COLUMN request_id BIGINT REFERENCES service_request (id) ON DELETE CASCADE,
    ADD COLUMN read_at    TIMESTAMPTZ;

-- "My notifications", newest first, and the unread counter in the page header.
CREATE INDEX ix_notification_user ON notification (user_id, created_at DESC);
CREATE INDEX ix_notification_unread ON notification (user_id) WHERE read_at IS NULL;
