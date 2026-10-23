CREATE TABLE knowledge_update_source (
 id VARCHAR(64) PRIMARY KEY,
 title VARCHAR(100) NOT NULL,
 kind VARCHAR(16) NOT NULL,
 source_key VARCHAR(128) NOT NULL,
 source_url VARCHAR(500),
 category VARCHAR(16) NOT NULL,
 target_scene VARCHAR(64) NOT NULL DEFAULT 'GENERAL',
 document_type VARCHAR(32) NOT NULL DEFAULT 'GUIDELINE',
 keywords VARCHAR(500),
 enabled BOOLEAN NOT NULL DEFAULT FALSE,
 auto_publish BOOLEAN NOT NULL DEFAULT FALSE,
 interval_hours INT NOT NULL DEFAULT 24,
 next_run_at DATETIME(6) NOT NULL,
 running_until DATETIME(6),
 last_checked_at DATETIME(6),
 last_error VARCHAR(500),
 created_by BIGINT NOT NULL,
 UNIQUE KEY uk_knowledge_source (kind, source_key),
 INDEX idx_knowledge_due (enabled, next_run_at)
);

CREATE TABLE knowledge_update_candidate (
 id VARCHAR(64) PRIMARY KEY,
 source_id VARCHAR(64) NOT NULL,
 content_hash VARCHAR(64) NOT NULL,
 content MEDIUMTEXT NOT NULL,
 summary TEXT NOT NULL,
 model_used BOOLEAN NOT NULL,
 source_reference VARCHAR(500) NOT NULL,
 status VARCHAR(32) NOT NULL DEFAULT 'PENDING',
 review_note VARCHAR(2000),
 reviewed_by BIGINT,
 document_id BIGINT,
 created_at DATETIME(6) NOT NULL,
 reviewed_at DATETIME(6),
 UNIQUE KEY uk_knowledge_candidate (source_id, content_hash)
);
