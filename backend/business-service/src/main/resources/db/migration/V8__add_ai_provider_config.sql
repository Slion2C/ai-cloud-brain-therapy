CREATE TABLE IF NOT EXISTS ai_provider_config (
  id BIGINT NOT NULL AUTO_INCREMENT,
  config_type VARCHAR(32) NOT NULL,
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  base_url VARCHAR(255),
  api_key VARCHAR(512),
  model VARCHAR(128),
  timeout_seconds INT,
  top_k INT,
  sync_on_startup BOOLEAN,
  collection_name VARCHAR(128),
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_ai_provider_config_type (config_type)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
