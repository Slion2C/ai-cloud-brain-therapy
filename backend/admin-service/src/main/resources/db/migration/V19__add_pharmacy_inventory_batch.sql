CREATE TABLE IF NOT EXISTS pharmacy_inventory_batch (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  inventory_id BIGINT NOT NULL,
  batch_no VARCHAR(128) NOT NULL,
  manufacturer VARCHAR(128),
  production_date DATE,
  expire_date DATE,
  package_unit VARCHAR(32) NOT NULL DEFAULT 'box',
  min_unit VARCHAR(32) NOT NULL DEFAULT 'piece',
  conversion_rate INT NOT NULL DEFAULT 1,
  package_quantity INT NOT NULL DEFAULT 0,
  min_unit_quantity INT NOT NULL DEFAULT 0,
  locked_min_unit_quantity INT NOT NULL DEFAULT 0,
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  location VARCHAR(128),
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT uk_pharmacy_batch_inventory_no UNIQUE (inventory_id, batch_no),
  CONSTRAINT fk_pharmacy_batch_inventory FOREIGN KEY (inventory_id) REFERENCES pharmacy_inventory(id),
  INDEX idx_pharmacy_batch_inventory (inventory_id),
  INDEX idx_pharmacy_batch_expire_date (expire_date),
  INDEX idx_pharmacy_batch_enabled (enabled)
);

SET @schema_name = DATABASE();

SET @sql = (
  SELECT IF(COUNT(*) = 0,
    'ALTER TABLE pharmacy_transaction ADD COLUMN batch_id BIGINT NULL',
    'SELECT 1')
  FROM information_schema.columns
  WHERE table_schema = @schema_name AND table_name = 'pharmacy_transaction' AND column_name = 'batch_id'
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @sql = (
  SELECT IF(COUNT(*) = 0,
    'ALTER TABLE pharmacy_transaction ADD COLUMN batch_no VARCHAR(128) NULL',
    'SELECT 1')
  FROM information_schema.columns
  WHERE table_schema = @schema_name AND table_name = 'pharmacy_transaction' AND column_name = 'batch_no'
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @sql = (
  SELECT IF(COUNT(*) = 0,
    'ALTER TABLE pharmacy_transaction ADD COLUMN manufacturer VARCHAR(128) NULL',
    'SELECT 1')
  FROM information_schema.columns
  WHERE table_schema = @schema_name AND table_name = 'pharmacy_transaction' AND column_name = 'manufacturer'
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @sql = (
  SELECT IF(COUNT(*) = 0,
    'ALTER TABLE pharmacy_transaction ADD COLUMN expire_date DATE NULL',
    'SELECT 1')
  FROM information_schema.columns
  WHERE table_schema = @schema_name AND table_name = 'pharmacy_transaction' AND column_name = 'expire_date'
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @sql = (
  SELECT IF(COUNT(*) = 0,
    'ALTER TABLE pharmacy_transaction ADD COLUMN package_unit VARCHAR(32) NULL',
    'SELECT 1')
  FROM information_schema.columns
  WHERE table_schema = @schema_name AND table_name = 'pharmacy_transaction' AND column_name = 'package_unit'
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @sql = (
  SELECT IF(COUNT(*) = 0,
    'ALTER TABLE pharmacy_transaction ADD COLUMN min_unit VARCHAR(32) NULL',
    'SELECT 1')
  FROM information_schema.columns
  WHERE table_schema = @schema_name AND table_name = 'pharmacy_transaction' AND column_name = 'min_unit'
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @sql = (
  SELECT IF(COUNT(*) = 0,
    'ALTER TABLE pharmacy_transaction ADD COLUMN conversion_rate INT NULL',
    'SELECT 1')
  FROM information_schema.columns
  WHERE table_schema = @schema_name AND table_name = 'pharmacy_transaction' AND column_name = 'conversion_rate'
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @sql = (
  SELECT IF(COUNT(*) = 0,
    'ALTER TABLE pharmacy_transaction ADD COLUMN min_unit_quantity INT NULL',
    'SELECT 1')
  FROM information_schema.columns
  WHERE table_schema = @schema_name AND table_name = 'pharmacy_transaction' AND column_name = 'min_unit_quantity'
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

INSERT INTO pharmacy_inventory_batch (
  inventory_id,
  batch_no,
  manufacturer,
  production_date,
  expire_date,
  package_unit,
  min_unit,
  conversion_rate,
  package_quantity,
  min_unit_quantity,
  locked_min_unit_quantity,
  enabled,
  location,
  created_at,
  updated_at
)
SELECT
  pi.id,
  CONCAT('INIT-', pi.id),
  'default manufacturer',
  CURRENT_DATE,
  DATE_ADD(CURRENT_DATE, INTERVAL 2 YEAR),
  'box',
  'piece',
  1,
  COALESCE(pi.stock_quantity, 0),
  COALESCE(pi.stock_quantity, 0),
  0,
  COALESCE(pi.enabled, TRUE),
  'default location',
  CURRENT_TIMESTAMP(6),
  CURRENT_TIMESTAMP(6)
FROM pharmacy_inventory pi
WHERE NOT EXISTS (
  SELECT 1 FROM pharmacy_inventory_batch b WHERE b.inventory_id = pi.id
);
