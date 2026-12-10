CREATE TABLE IF NOT EXISTS ta_attendance_outage (
    outage_id bigint NOT NULL AUTO_INCREMENT,
    outage_date date NOT NULL,
    employee_id int DEFAULT NULL,
    scope_key int GENERATED ALWAYS AS (COALESCE(employee_id, 0)) STORED,
    outage_type varchar(20) NOT NULL,
    remarks varchar(240) NOT NULL,
    PRIMARY KEY (outage_id),
    UNIQUE KEY ux_attendance_outage_scope (outage_date, scope_key),
    CHECK (employee_id IS NULL OR employee_id > 0),
    CHECK (outage_type IN ('NETWORK', 'APPLICATION', 'DEVICE', 'OTHER'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
