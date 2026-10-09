ALTER TABLE knowledge_update_source
    ADD COLUMN target_scene VARCHAR(64) NOT NULL DEFAULT 'GENERAL';

ALTER TABLE knowledge_update_source
    ADD COLUMN document_type VARCHAR(32) NOT NULL DEFAULT 'GUIDELINE';

ALTER TABLE knowledge_update_source
    ADD COLUMN keywords VARCHAR(500);
