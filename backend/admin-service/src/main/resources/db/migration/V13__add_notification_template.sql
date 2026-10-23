CREATE TABLE IF NOT EXISTS notification_template (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    message_type VARCHAR(64) NOT NULL,
    receiver_type VARCHAR(32) NOT NULL,
    scene_name VARCHAR(128) NOT NULL,
    title_template VARCHAR(128) NOT NULL,
    content_template TEXT NOT NULL,
    template_enabled BIT(1) NOT NULL DEFAULT b'1',
    websocket_enabled BIT(1) NOT NULL DEFAULT b'1',
    sse_enabled BIT(1) NOT NULL DEFAULT b'1',
    remark VARCHAR(512) NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_by VARCHAR(64) NULL,
    CONSTRAINT uk_notification_template_type_receiver UNIQUE (message_type, receiver_type)
);

INSERT INTO notification_template
(message_type, receiver_type, scene_name, title_template, content_template, template_enabled, websocket_enabled, sse_enabled, remark)
SELECT 'PRESCRIPTION_HIGH_RISK', 'DOCTOR', 'High risk prescription', CONCAT('$', '{title}'), CONCAT('$', '{content}'), b'1', b'1', b'1', 'Doctor alert for high risk prescription'
WHERE NOT EXISTS (
    SELECT 1 FROM notification_template WHERE message_type = 'PRESCRIPTION_HIGH_RISK' AND receiver_type = 'DOCTOR'
);

INSERT INTO notification_template
(message_type, receiver_type, scene_name, title_template, content_template, template_enabled, websocket_enabled, sse_enabled, remark)
SELECT 'EXAM_RESULT_COMPLETED', 'PATIENT', 'Exam result completed', CONCAT('$', '{title}'), CONCAT('$', '{content}'), b'1', b'1', b'1', 'Patient alert for completed exam result'
WHERE NOT EXISTS (
    SELECT 1 FROM notification_template WHERE message_type = 'EXAM_RESULT_COMPLETED' AND receiver_type = 'PATIENT'
);

INSERT INTO notification_template
(message_type, receiver_type, scene_name, title_template, content_template, template_enabled, websocket_enabled, sse_enabled, remark)
SELECT 'EXAM_RESULT_COMPLETED', 'DOCTOR', 'Exam result returned', CONCAT('$', '{title}'), CONCAT('$', '{content}'), b'1', b'1', b'1', 'Doctor alert for completed exam result'
WHERE NOT EXISTS (
    SELECT 1 FROM notification_template WHERE message_type = 'EXAM_RESULT_COMPLETED' AND receiver_type = 'DOCTOR'
);

INSERT INTO notification_template
(message_type, receiver_type, scene_name, title_template, content_template, template_enabled, websocket_enabled, sse_enabled, remark)
SELECT 'LAB_RESULT_COMPLETED', 'PATIENT', 'Lab result completed', CONCAT('$', '{title}'), CONCAT('$', '{content}'), b'1', b'1', b'1', 'Patient alert for completed lab result'
WHERE NOT EXISTS (
    SELECT 1 FROM notification_template WHERE message_type = 'LAB_RESULT_COMPLETED' AND receiver_type = 'PATIENT'
);

INSERT INTO notification_template
(message_type, receiver_type, scene_name, title_template, content_template, template_enabled, websocket_enabled, sse_enabled, remark)
SELECT 'LAB_RESULT_COMPLETED', 'DOCTOR', 'Lab result returned', CONCAT('$', '{title}'), CONCAT('$', '{content}'), b'1', b'1', b'1', 'Doctor alert for completed lab result'
WHERE NOT EXISTS (
    SELECT 1 FROM notification_template WHERE message_type = 'LAB_RESULT_COMPLETED' AND receiver_type = 'DOCTOR'
);

INSERT INTO notification_template
(message_type, receiver_type, scene_name, title_template, content_template, template_enabled, websocket_enabled, sse_enabled, remark)
SELECT 'PHARMACY_DISPENSED', 'PATIENT', 'Pharmacy dispensed', CONCAT('$', '{title}'), CONCAT('$', '{content}'), b'1', b'1', b'1', 'Patient alert for pharmacy dispensing'
WHERE NOT EXISTS (
    SELECT 1 FROM notification_template WHERE message_type = 'PHARMACY_DISPENSED' AND receiver_type = 'PATIENT'
);

INSERT INTO notification_template
(message_type, receiver_type, scene_name, title_template, content_template, template_enabled, websocket_enabled, sse_enabled, remark)
SELECT 'OUTPATIENT_VISIT_COMPLETED', 'PATIENT', 'Outpatient visit completed', CONCAT('$', '{title}'), CONCAT('$', '{content}'), b'1', b'1', b'1', 'Patient alert for completed outpatient visit'
WHERE NOT EXISTS (
    SELECT 1 FROM notification_template WHERE message_type = 'OUTPATIENT_VISIT_COMPLETED' AND receiver_type = 'PATIENT'
);

INSERT INTO notification_template
(message_type, receiver_type, scene_name, title_template, content_template, template_enabled, websocket_enabled, sse_enabled, remark)
SELECT 'SYSTEM', 'ADMIN', 'System notification', CONCAT('$', '{title}'), CONCAT('$', '{content}'), b'1', b'1', b'1', 'Admin system notification'
WHERE NOT EXISTS (
    SELECT 1 FROM notification_template WHERE message_type = 'SYSTEM' AND receiver_type = 'ADMIN'
);

CREATE INDEX idx_notification_template_message_type ON notification_template(message_type);
CREATE INDEX idx_notification_template_receiver_type ON notification_template(receiver_type);
