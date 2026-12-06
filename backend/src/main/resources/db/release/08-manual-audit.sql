CREATE TABLE IF NOT EXISTS ta_manual_audit (
    audit_id bigint NOT NULL AUTO_INCREMENT,
    occurred_at_utc datetime(6) NOT NULL DEFAULT (UTC_TIMESTAMP(6)),
    actor_user_id varchar(50) NOT NULL,
    record_type varchar(40) NOT NULL,
    record_key varchar(100) NOT NULL,
    action varchar(24) NOT NULL,
    before_values json,
    after_values json,
    reason varchar(500),
    PRIMARY KEY (audit_id),
    KEY ix_manual_audit_record (record_type, record_key, audit_id),
    KEY ix_manual_audit_actor (actor_user_id, audit_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
