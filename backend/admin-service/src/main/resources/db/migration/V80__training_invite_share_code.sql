-- Lets a teacher open the student registration link again. Older rows stay null until a new code is issued.
ALTER TABLE training_invite
    ADD COLUMN share_code VARCHAR(16) NULL;
