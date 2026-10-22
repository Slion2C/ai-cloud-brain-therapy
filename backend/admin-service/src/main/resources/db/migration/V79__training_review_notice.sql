-- Remembers which case content hash already produced a review request, so other teachers are not notified again until the case changes.
CREATE TABLE IF NOT EXISTS training_review_notice (
    case_id BIGINT NOT NULL PRIMARY KEY,
    content_hash CHAR(64) NOT NULL,
    preferred_reviewer_id BIGINT NULL,
    notified_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
);
