SET @ta_release_ddl = IF(EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'ta_leave_type' AND column_name = 'MONTHLY_ACCRUAL_DAYS'
), 'DO 0', 'ALTER TABLE ta_leave_type ADD COLUMN MONTHLY_ACCRUAL_DAYS DECIMAL(5,2) NOT NULL DEFAULT 2.50');
PREPARE ta_release_stmt FROM @ta_release_ddl;
EXECUTE ta_release_stmt;
DEALLOCATE PREPARE ta_release_stmt;

CREATE TABLE IF NOT EXISTS ta_leave_accrual_schedule (
    schedule_id tinyint NOT NULL PRIMARY KEY,
    completed_at_utc datetime(6) NOT NULL,
    accrual_month char(7) NOT NULL,
    processed_employees int NOT NULL
) ENGINE=InnoDB;
