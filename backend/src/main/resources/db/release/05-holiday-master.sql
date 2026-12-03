CREATE TABLE IF NOT EXISTS ta_holiday (
    holiday_date date NOT NULL,
    holiday_name varchar(120) NOT NULL,
    notes varchar(500) DEFAULT NULL,
    PRIMARY KEY (holiday_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
