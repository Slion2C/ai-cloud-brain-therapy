ALTER TABLE ai_call_log
  MODIFY COLUMN request_summary LONGTEXT,
  MODIFY COLUMN response_summary LONGTEXT;