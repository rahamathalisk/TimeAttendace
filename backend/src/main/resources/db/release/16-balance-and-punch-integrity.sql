-- Apply after 15 using a migration account. Existing openings stay under manual control.
SET @phase_ddl = IF(EXISTS (
    SELECT 1 FROM information_schema.columns WHERE table_schema = DATABASE()
        AND table_name = 'ta_leave_balance' AND column_name = 'AUTO_CARRY'),
    'SELECT 1', 'ALTER TABLE ta_leave_balance ADD COLUMN AUTO_CARRY BOOLEAN NOT NULL DEFAULT FALSE,
        ADD COLUMN ROW_VERSION BIGINT NOT NULL DEFAULT 0');
PREPARE phase_stmt FROM @phase_ddl;
EXECUTE phase_stmt;
DEALLOCATE PREPARE phase_stmt;

-- Preserve the original approval and reviewer. A reversed request no longer occupies the active punch key.
SET @phase_ddl = IF(EXISTS (
    SELECT 1 FROM information_schema.columns WHERE table_schema = DATABASE()
        AND table_name = 'ta_punch_correction_request' AND column_name = 'reversed_at_utc'),
    'SELECT 1', 'ALTER TABLE ta_punch_correction_request
        ADD COLUMN reversed_at_utc DATETIME(6) NULL,
        MODIFY COLUMN active_request TINYINT GENERATED ALWAYS AS
            (CASE WHEN request_status <> ''REJECTED'' AND reversed_at_utc IS NULL THEN 1 END) STORED');
PREPARE phase_stmt FROM @phase_ddl;
EXECUTE phase_stmt;
DEALLOCATE PREPARE phase_stmt;
