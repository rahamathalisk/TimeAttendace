-- Phase 5, standalone and shared portal. Apply after 17. No historical backfill.
CREATE TABLE IF NOT EXISTS ta_approval_cover (
    leave_app_id INT NOT NULL,
    workflow_type VARCHAR(12) NOT NULL,
    step_no SMALLINT UNSIGNED NOT NULL,
    substitute VARCHAR(50),
    valid_from DATE,
    valid_to DATE,
    assigned_at DATETIME(6),
    reminded_at DATETIME(6),
    decision_by VARCHAR(50),
    revision INT NOT NULL DEFAULT 0,
    PRIMARY KEY (leave_app_id,workflow_type,step_no),
    CHECK (valid_from IS NULL OR valid_from <= valid_to)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS ta_month_review (
    report_month CHAR(7) NOT NULL PRIMARY KEY,
    review_state VARCHAR(10) NOT NULL,
    report_hash CHAR(64) NOT NULL,
    export_ref VARCHAR(80) NOT NULL UNIQUE,
    reviewer VARCHAR(50) NOT NULL,
    reviewed_at DATETIME(6) NOT NULL,
    reason VARCHAR(500) NOT NULL,
    revision INT NOT NULL,
    CHECK (review_state IN ('SIGNED','REOPENED'))
) ENGINE=InnoDB;
