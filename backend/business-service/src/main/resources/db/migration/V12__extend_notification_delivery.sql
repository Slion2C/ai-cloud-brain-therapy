ALTER TABLE notification_message
    ADD COLUMN event_id VARCHAR(64) NULL,
    ADD COLUMN delivery_status VARCHAR(32) NOT NULL DEFAULT 'PENDING',
    ADD COLUMN retry_count INT NOT NULL DEFAULT 0,
    ADD COLUMN last_attempt_at DATETIME(6) NULL,
    ADD COLUMN next_retry_at DATETIME(6) NULL,
    ADD COLUMN delivered_at DATETIME(6) NULL,
    ADD COLUMN acked_at DATETIME(6) NULL,
    ADD COLUMN last_error VARCHAR(512) NULL;

UPDATE notification_message
SET event_id = CONCAT('notification:', id)
WHERE event_id IS NULL OR event_id = '';

ALTER TABLE notification_message
    MODIFY event_id VARCHAR(64) NOT NULL;

CREATE UNIQUE INDEX uk_notification_event_id ON notification_message(event_id);
CREATE INDEX idx_notification_receiver_delivery ON notification_message(receiver_type, receiver_id, delivery_status, acked_at);
CREATE INDEX idx_notification_delivery_retry ON notification_message(delivery_status, next_retry_at, retry_count);
