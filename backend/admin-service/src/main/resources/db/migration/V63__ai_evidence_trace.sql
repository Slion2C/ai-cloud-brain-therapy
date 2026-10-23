-- Structured evidence metadata for AIC evaluation and safety audits.
-- Deliberately excludes patient text, images, prompts and raw model responses.
ALTER TABLE ai_call_log ADD COLUMN evidence_trace_json LONGTEXT NULL;
