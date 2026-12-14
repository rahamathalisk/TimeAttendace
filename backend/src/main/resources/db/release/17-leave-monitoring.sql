-- Apply after migration 16 on either deployment. No backfill or changes to legacy tables.
CREATE TABLE IF NOT EXISTS ta_leave_accrual_run (
    run_id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    accrual_month CHAR(7) NOT NULL,
    run_source VARCHAR(12) NOT NULL,
    result VARCHAR(20) NOT NULL,
    processed_employees INT NOT NULL DEFAULT 0,
    actor VARCHAR(100) NOT NULL,
    recorded_at_utc DATETIME(6) NOT NULL,
    INDEX ix_accrual_run_month (accrual_month, run_id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS ta_leave_staffing (
    dept_code INT NOT NULL PRIMARY KEY,
    minimum_staff INT NOT NULL,
    CHECK (minimum_staff BETWEEN 0 AND 9999)
) ENGINE=InnoDB;
