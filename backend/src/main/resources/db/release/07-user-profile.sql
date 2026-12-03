CREATE TABLE IF NOT EXISTS ta_user_profile_photo (
    user_id varchar(50) COLLATE utf8mb4_bin NOT NULL,
    photo blob NOT NULL,
    PRIMARY KEY (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
