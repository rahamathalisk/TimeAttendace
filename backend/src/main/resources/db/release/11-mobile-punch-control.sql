CREATE TABLE IF NOT EXISTS ta_mobile_punch_block (
    employee_no varchar(8) NOT NULL,
    PRIMARY KEY (employee_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

DELIMITER $$
CREATE TRIGGER IF NOT EXISTS ta_block_mobile_punch_insert
BEFORE INSERT ON ta_time_attend_data
FOR EACH ROW
BEGIN
    IF NEW.TRNT_TYPE IN (1, 2) AND (NEW.PROG_ID = 'MOB_ATTEND' OR NEW.CRE_PROG_ID = 'MOB_ATTEND') THEN
        IF EXISTS (
            SELECT 1 FROM ta_mobile_punch_block AS block
            WHERE block.employee_no = COALESCE(
                (SELECT employee.EmpNo FROM ta_employee AS employee WHERE employee.EmpSeq = NEW.EMPSEQ),
                NULLIF(TRIM(NEW.EMPNO), '')
            )
            FOR SHARE
        ) THEN
            SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Mobile attendance punches are stopped for this employee.';
        END IF;
    END IF;
END$$
DELIMITER ;
