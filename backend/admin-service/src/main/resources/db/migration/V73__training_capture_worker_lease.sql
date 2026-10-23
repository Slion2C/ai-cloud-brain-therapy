-- Lease ownership prevents a rolling restart or an expired worker from
-- interrupting another instance's real-visit capture task.
ALTER TABLE training_case_capture_job
  ADD COLUMN worker_token VARCHAR(64) NULL,
  ADD COLUMN lease_expires_at DATETIME(6) NULL,
  ADD KEY idx_capture_lease (status, lease_expires_at);
