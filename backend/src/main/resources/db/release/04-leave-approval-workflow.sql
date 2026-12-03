-- Add per-employee approval levels and snapshots for new submissions.
CREATE TABLE IF NOT EXISTS ta_leave_workflow_config (
    EMP_SEQ int NOT NULL,
    STEP_NO smallint unsigned NOT NULL,
    APPROVER_USER_ID varchar(50) NOT NULL,
    PRIMARY KEY (EMP_SEQ, STEP_NO),
    UNIQUE KEY uq_workflow_config_approver (EMP_SEQ, APPROVER_USER_ID)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS ta_leave_workflow_step (
    LEAVE_APP_ID int NOT NULL,
    WORKFLOW_TYPE varchar(12) NOT NULL,
    STEP_NO smallint unsigned NOT NULL,
    APPROVER_USER_ID varchar(50) NOT NULL,
    STEP_STATUS varchar(12) NOT NULL,
    DECIDED_AT datetime(6) DEFAULT NULL,
    PRIMARY KEY (LEAVE_APP_ID, WORKFLOW_TYPE, STEP_NO),
    KEY ix_workflow_inbox (APPROVER_USER_ID, STEP_STATUS, WORKFLOW_TYPE),
    CONSTRAINT fk_workflow_step_application FOREIGN KEY (LEAVE_APP_ID)
        REFERENCES ta_leave_apply (LEAVE_APP_ID) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
