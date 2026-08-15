ALTER TABLE data_source
    ADD COLUMN connection_mode VARCHAR(32) NOT NULL DEFAULT 'MANAGED_REF' AFTER connection_ref,
    ADD COLUMN jdbc_url VARCHAR(1024) NULL AFTER connection_mode,
    ADD COLUMN username VARCHAR(255) NULL AFTER jdbc_url,
    ADD COLUMN password_ciphertext TEXT NULL AFTER username,
    ADD COLUMN last_sync_at DATETIME(3) NULL AFTER password_ciphertext,
    ADD COLUMN last_sync_status VARCHAR(32) NULL AFTER last_sync_at,
    ADD COLUMN last_sync_message VARCHAR(1000) NULL AFTER last_sync_status;
