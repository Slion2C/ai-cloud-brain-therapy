ALTER TABLE rag_document
  ADD COLUMN original_filename VARCHAR(255) NULL,
  ADD COLUMN file_size BIGINT NULL,
  ADD COLUMN scene VARCHAR(64) NOT NULL DEFAULT 'GENERAL',
  ADD COLUMN status VARCHAR(32) NOT NULL DEFAULT 'READY',
  ADD COLUMN chunk_count INT NOT NULL DEFAULT 0,
  ADD COLUMN vector_status VARCHAR(32) NOT NULL DEFAULT 'PENDING',
  ADD COLUMN vector_synced_at DATETIME(6) NULL,
  ADD COLUMN vector_error_message VARCHAR(1000) NULL,
  ADD COLUMN updated_at DATETIME(6) NULL;

ALTER TABLE rag_document
  ADD UNIQUE KEY uk_rag_document_title (title),
  ADD KEY idx_rag_document_scene (scene),
  ADD KEY idx_rag_document_vector_status (vector_status);

ALTER TABLE rag_chunk
  ADD COLUMN chunk_index INT NOT NULL DEFAULT 0,
  ADD COLUMN start_offset INT NOT NULL DEFAULT 0,
  ADD COLUMN end_offset INT NOT NULL DEFAULT 0,
  ADD COLUMN vector_synced BOOLEAN NOT NULL DEFAULT FALSE,
  ADD COLUMN vector_synced_at DATETIME(6) NULL,
  ADD COLUMN vector_error_message VARCHAR(1000) NULL,
  ADD COLUMN updated_at DATETIME(6) NULL;

ALTER TABLE rag_chunk
  ADD KEY idx_rag_chunk_document_index (document_id, chunk_index),
  ADD KEY idx_rag_chunk_vector_synced (vector_synced);
