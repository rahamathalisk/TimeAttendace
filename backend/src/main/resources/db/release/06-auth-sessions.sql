CREATE TABLE IF NOT EXISTS ta_auth_session (
    session_id char(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    user_id varchar(50) NOT NULL,
    expires_at_ms bigint NOT NULL,
    PRIMARY KEY (session_id),
    KEY ix_auth_session_user_expiry (user_id, expires_at_ms)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
