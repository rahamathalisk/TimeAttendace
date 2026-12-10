CREATE TABLE IF NOT EXISTS ta_leave_accrual_schedule (
    schedule_id tinyint NOT NULL PRIMARY KEY,
    completed_at_utc datetime(6) NOT NULL,
    accrual_month char(7) NOT NULL,
    processed_employees int NOT NULL
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS ta_portal_leave_accrual_rate (
    leave_type_id int NOT NULL PRIMARY KEY,
    monthly_accrual_days decimal(5,2) NOT NULL
) ENGINE=InnoDB;
