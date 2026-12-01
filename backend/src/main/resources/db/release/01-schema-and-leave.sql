-- MySQL 8. Run with the intended database selected and stop on the first SQL error.
-- Re-run after a partial deployment. Existing business rows are not updated or removed.

SET @ta_release_ddl = IF(NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'ta_department' AND column_name = 'DeptNameAr'),
    'ALTER TABLE ta_department ADD COLUMN DeptNameAr varchar(100) NULL', 'DO 0');
PREPARE ta_release_stmt FROM @ta_release_ddl;
EXECUTE ta_release_stmt;
DEALLOCATE PREPARE ta_release_stmt;

SET @ta_release_ddl = IF(NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'ta_time_attend_summry' AND column_name = 'LeaveCode'),
    'ALTER TABLE ta_time_attend_summry ADD COLUMN LeaveCode varchar(10) NULL', 'DO 0');
PREPARE ta_release_stmt FROM @ta_release_ddl;
EXECUTE ta_release_stmt;
DEALLOCATE PREPARE ta_release_stmt;

SET @ta_release_ddl = IF(NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'ta_time_attend_summry' AND column_name = 'LeaveHours'),
    'ALTER TABLE ta_time_attend_summry ADD COLUMN LeaveHours int NULL', 'DO 0');
PREPARE ta_release_stmt FROM @ta_release_ddl;
EXECUTE ta_release_stmt;
DEALLOCATE PREPARE ta_release_stmt;

SET @ta_release_ddl = IF(EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'ta_office_loc_pins' AND column_name = 'ID' AND extra NOT LIKE '%auto_increment%') AND NOT EXISTS (SELECT 1 FROM information_schema.statistics WHERE table_schema = DATABASE() AND table_name = 'ta_office_loc_pins' AND index_name = 'PRIMARY'),
    'ALTER TABLE ta_office_loc_pins MODIFY COLUMN ID int NOT NULL AUTO_INCREMENT, ADD PRIMARY KEY (ID)', 'DO 0');
PREPARE ta_release_stmt FROM @ta_release_ddl;
EXECUTE ta_release_stmt;
DEALLOCATE PREPARE ta_release_stmt;

SET @ta_release_ddl = IF(EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'ta_shift' AND column_name = 'WorkHours' AND column_type = 'decimal(2,1)' AND is_nullable = 'YES' AND column_default IS NULL),
    'ALTER TABLE ta_shift MODIFY COLUMN WorkHours decimal(5,2) NULL DEFAULT NULL', 'DO 0');
PREPARE ta_release_stmt FROM @ta_release_ddl;
EXECUTE ta_release_stmt;
DEALLOCATE PREPARE ta_release_stmt;

CREATE TABLE IF NOT EXISTS `ta_leave_type` (
  `LEAVE_TYPE_ID` int NOT NULL AUTO_INCREMENT,
  `ALLOW_HALF_DAY` varchar(1) DEFAULT NULL,
  `CNTRYCD` int NOT NULL,
  `CRE_BY` varchar(30) DEFAULT NULL,
  `CRE_DT` datetime(6) DEFAULT NULL,
  `IS_PAID` varchar(1) NOT NULL,
  `LEAVE_CODE` varchar(10) NOT NULL,
  `LEAVE_NAME` varchar(100) NOT NULL,
  `LEAVE_NAME_AR` varchar(100) DEFAULT NULL,
  `MAX_DAYS_PER_YEAR` decimal(38,2) NOT NULL,
  `REQUIRES_ATTACHMENT` varchar(1) DEFAULT NULL,
  `STATUS` varchar(1) NOT NULL,
  `UPD_BY` varchar(30) DEFAULT NULL,
  `UPD_DT` datetime(6) DEFAULT NULL,
  PRIMARY KEY (`LEAVE_TYPE_ID`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `ta_leave_balance` (
  `BALANCE_ID` int NOT NULL AUTO_INCREMENT,
  `ACCRUED_DAYS` decimal(38,2) NOT NULL,
  `BALANCE_DAYS` decimal(38,2) DEFAULT NULL,
  `CNTRYCD` int NOT NULL,
  `CRE_BY` varchar(30) DEFAULT NULL,
  `CRE_DT` datetime(6) DEFAULT NULL,
  `EMPNO` varchar(10) NOT NULL,
  `EMPSEQ` int NOT NULL,
  `ENTITLED_DAYS` decimal(38,2) NOT NULL,
  `EXCESS_DAYS` decimal(38,2) NOT NULL,
  `LAST_ACCRUAL_MONTH` varchar(7) DEFAULT NULL,
  `LEAVE_YEAR` int NOT NULL,
  `OPENING_BALANCE` decimal(38,2) NOT NULL,
  `PENDING_DAYS` decimal(38,2) NOT NULL,
  `STATUS` varchar(1) NOT NULL,
  `UPD_BY` varchar(30) DEFAULT NULL,
  `UPD_DT` datetime(6) DEFAULT NULL,
  `USED_DAYS` decimal(38,2) NOT NULL,
  `LEAVE_TYPE_ID` int NOT NULL,
  PRIMARY KEY (`BALANCE_ID`),
  KEY `fk_ta_leave_balance_type` (`LEAVE_TYPE_ID`),
  CONSTRAINT `fk_ta_leave_balance_type` FOREIGN KEY (`LEAVE_TYPE_ID`) REFERENCES `ta_leave_type` (`LEAVE_TYPE_ID`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `ta_leave_apply` (
  `LEAVE_APP_ID` int NOT NULL AUTO_INCREMENT,
  `ACTUAL_DAYS` decimal(38,2) DEFAULT NULL,
  `APPROVAL_STATUS` varchar(20) NOT NULL,
  `ATTACHMENT_NAME` varchar(255) DEFAULT NULL,
  `ATTACHMENT_PATH` varchar(500) DEFAULT NULL,
  `CNTRYCD` int NOT NULL,
  `CONTACT_ADDRESS` varchar(300) DEFAULT NULL,
  `CONTACT_PHONE` varchar(20) DEFAULT NULL,
  `CRE_BY` varchar(30) DEFAULT NULL,
  `CRE_DT` datetime(6) DEFAULT NULL,
  `DOCNO` int NOT NULL,
  `EMPNO` varchar(10) NOT NULL,
  `EMPSEQ` int NOT NULL,
  `FROM_DATE` date NOT NULL,
  `HALF_DAY_PERIOD` varchar(15) DEFAULT NULL,
  `IS_HALF_DAY` varchar(1) DEFAULT NULL,
  `REASON` varchar(500) DEFAULT NULL,
  `RESUMPTION_APPROVED_BY` varchar(30) DEFAULT NULL,
  `RESUMPTION_APPROVED_DT` datetime(6) DEFAULT NULL,
  `RESUMPTION_DATE` date DEFAULT NULL,
  `RESUMPTION_REMARKS` varchar(500) DEFAULT NULL,
  `RESUMPTION_STATUS` varchar(20) DEFAULT NULL,
  `STATUS` varchar(1) NOT NULL,
  `TO_DATE` date NOT NULL,
  `TOTAL_DAYS` decimal(38,2) NOT NULL,
  `UPD_BY` varchar(30) DEFAULT NULL,
  `UPD_DT` datetime(6) DEFAULT NULL,
  `LEAVE_TYPE_ID` int NOT NULL,
  PRIMARY KEY (`LEAVE_APP_ID`),
  KEY `FKqmfede5ic8dxroesv86dm44xd` (`LEAVE_TYPE_ID`),
  CONSTRAINT `FKqmfede5ic8dxroesv86dm44xd` FOREIGN KEY (`LEAVE_TYPE_ID`) REFERENCES `ta_leave_type` (`LEAVE_TYPE_ID`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `ta_leave_action_log` (
  `ACTION_ID` int NOT NULL AUTO_INCREMENT,
  `ACTION_BY` varchar(30) NOT NULL,
  `ACTION_BY_NAME` varchar(100) DEFAULT NULL,
  `ACTION_DATE` datetime(6) NOT NULL,
  `ACTION_TYPE` varchar(20) NOT NULL,
  `COMMENTS` varchar(500) DEFAULT NULL,
  `LEAVE_APP_ID` int NOT NULL,
  PRIMARY KEY (`ACTION_ID`),
  KEY `fk_ta_leave_action_application` (`LEAVE_APP_ID`),
  CONSTRAINT `fk_ta_leave_action_application` FOREIGN KEY (`LEAVE_APP_ID`) REFERENCES `ta_leave_apply` (`LEAVE_APP_ID`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `ta_leave_accrual_log` (
  `ACCRUAL_ID` int NOT NULL AUTO_INCREMENT,
  `ACCRUAL_MONTH` varchar(7) DEFAULT NULL,
  `ACCRUAL_TYPE` varchar(30) NOT NULL,
  `BALANCE_AFTER` decimal(38,2) NOT NULL,
  `BALANCE_BEFORE` decimal(38,2) NOT NULL,
  `CRE_BY` varchar(30) DEFAULT NULL,
  `CRE_DT` datetime(6) DEFAULT NULL,
  `DAYS_ADDED` decimal(38,2) NOT NULL,
  `DAYS_CREDITED` decimal(38,2) NOT NULL,
  `DAYS_IGNORED_ABOVE_90` decimal(38,2) NOT NULL,
  `EMP_NAME` varchar(300) DEFAULT NULL,
  `EMPNO` varchar(10) NOT NULL,
  `EMPSEQ` int NOT NULL,
  `LEAVE_CODE` varchar(20) DEFAULT NULL,
  `LEAVE_TYPE_ID` int NOT NULL,
  `LEAVE_YEAR` int NOT NULL,
  `REMARKS` varchar(500) DEFAULT NULL,
  `TOTAL_EXCESS_TRACKED` decimal(38,2) NOT NULL,
  PRIMARY KEY (`ACCRUAL_ID`),
  KEY idx_ta_leave_accrual_month (LEAVE_TYPE_ID, ACCRUAL_MONTH, ACCRUAL_TYPE, EMPSEQ)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

SET @ta_release_ddl = IF(NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'ta_leave_balance' AND column_name = 'EXCESS_DAYS'),
    'ALTER TABLE ta_leave_balance ADD COLUMN EXCESS_DAYS decimal(38,2) NOT NULL DEFAULT 0', 'DO 0');
PREPARE ta_release_stmt FROM @ta_release_ddl;
EXECUTE ta_release_stmt;
DEALLOCATE PREPARE ta_release_stmt;

SET @ta_release_ddl = IF(NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'ta_leave_balance' AND column_name = 'LAST_ACCRUAL_MONTH'),
    'ALTER TABLE ta_leave_balance ADD COLUMN LAST_ACCRUAL_MONTH varchar(7) NULL', 'DO 0');
PREPARE ta_release_stmt FROM @ta_release_ddl;
EXECUTE ta_release_stmt;
DEALLOCATE PREPARE ta_release_stmt;

-- Initial catalog follows the app defaults. Review these settings against your approved leave policy.
START TRANSACTION;

INSERT INTO ta_leave_type
    (CNTRYCD, LEAVE_CODE, LEAVE_NAME, MAX_DAYS_PER_YEAR, IS_PAID,
     REQUIRES_ATTACHMENT, ALLOW_HALF_DAY, STATUS, CRE_BY, CRE_DT)
SELECT 1, 'ANNUAL', 'Annual Leave', 30.00, 'Y', 'N', 'Y', 'A', 'LOCAL_SETUP', CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM ta_leave_type WHERE CNTRYCD = 1 AND LEAVE_CODE = 'ANNUAL');

INSERT INTO ta_leave_type
    (CNTRYCD, LEAVE_CODE, LEAVE_NAME, MAX_DAYS_PER_YEAR, IS_PAID,
     REQUIRES_ATTACHMENT, ALLOW_HALF_DAY, STATUS, CRE_BY, CRE_DT)
SELECT 1, 'UNPAID', 'Unpaid Leave', 0.00, 'N', 'N', 'Y', 'A', 'LOCAL_SETUP', CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM ta_leave_type WHERE CNTRYCD = 1 AND LEAVE_CODE = 'UNPAID');

COMMIT;
