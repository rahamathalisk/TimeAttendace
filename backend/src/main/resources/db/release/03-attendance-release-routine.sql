-- Install alongside the legacy routines. Run as the intended routine owner.
CREATE TABLE IF NOT EXISTS ta_attendance_release_lock (
    lock_id tinyint NOT NULL PRIMARY KEY
) ENGINE=InnoDB;
INSERT IGNORE INTO ta_attendance_release_lock (lock_id) VALUES (1);

DELIMITER ;;
CREATE PROCEDURE IF NOT EXISTS tap_attendsummry1_release(IN p_date date)
SQL SECURITY INVOKER
MODIFIES SQL DATA
BEGIN
    DECLARE acquired_lock tinyint;
    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        DROP TEMPORARY TABLE IF EXISTS tmp_ta_release_summary;
        RESIGNAL;
    END;

    IF p_date IS NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Attendance calculation requires a date';
    END IF;

    -- This row lock is held until the application's transaction commits.
    SELECT lock_id INTO acquired_lock FROM ta_attendance_release_lock WHERE lock_id = 1 FOR UPDATE;
    IF acquired_lock IS NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Attendance calculation lock row is missing';
    END IF;
    IF EXISTS (
        SELECT 1 FROM ta_time_attend_summry s JOIN ta_employee e ON e.EmpSeq = s.EmpSeq AND e.Status = 'A'
        WHERE s.TrntDate = p_date GROUP BY s.EmpSeq HAVING COUNT(*) > 1
    ) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Duplicate attendance summaries exist for this date';
    END IF;

    DROP TEMPORARY TABLE IF EXISTS tmp_ta_release_summary;
    CREATE TEMPORARY TABLE tmp_ta_release_summary (PRIMARY KEY (emp_seq))
    ENGINE=InnoDB AS
    WITH ranked_shifts AS (
        SELECT s.*,
            ROW_NUMBER() OVER (PARTITION BY EMPSEQ ORDER BY EffectiveFrom DESC, ShiftId DESC) AS position
        FROM ta_shift s
        WHERE EffectiveFrom IS NULL OR EffectiveFrom <= p_date
    ), shifts AS (
        SELECT EMPSEQ, shift1from, shift1To,
            CASE WHEN Shiftcode2 IS NOT NULL AND Shift2To IS NOT NULL THEN Shift2From END AS second_start,
            CASE WHEN Shiftcode2 IS NOT NULL AND Shift2From IS NOT NULL THEN Shift2To END AS second_end
        FROM ranked_shifts WHERE position = 1
    ), punches AS (
        SELECT p.EMPSEQ,
            MIN(CASE WHEN TRNT_TYPE = 1 AND (second_start IS NULL OR TIME(TRNT_TIME) < TIME(second_start))
                THEN TRNT_TIME END) AS first_in,
            MAX(CASE WHEN TRNT_TYPE = 2 AND (second_start IS NULL OR TIME(TRNT_TIME) <= TIME(second_start))
                THEN TRNT_TIME END) AS first_out,
            MIN(CASE WHEN TRNT_TYPE = 1 AND TIME(TRNT_TIME) >= TIME(second_start) THEN TRNT_TIME END) AS second_in,
            MAX(CASE WHEN TRNT_TYPE = 2 AND TIME(TRNT_TIME) > TIME(second_start) THEN TRNT_TIME END) AS second_out
        FROM ta_time_attend_data p JOIN shifts s ON s.EMPSEQ = p.EMPSEQ
        WHERE TRNT_DT = p_date AND (TASTATUS IS NULL OR TASTATUS <> 'D')
        GROUP BY p.EMPSEQ
    ), adjustments AS (
        SELECT EMPSEQ,
            SUM(CASE WHEN TRNT_TYPE = 'P' THEN TIMESTAMPDIFF(MINUTE, WORK_START_TIME, WORK_END_TIME) END) AS permission_minutes,
            SUM(CASE WHEN TRNT_TYPE IN ('C', 'O') THEN TIMESTAMPDIFF(MINUTE, WORK_START_TIME, WORK_END_TIME) END) AS duty_minutes
        FROM ta_time_attend_entry WHERE TRNT_DT = p_date AND STATUS <> 'D' GROUP BY EMPSEQ
    )
    SELECT e.EmpSeq AS emp_seq, e.EmpNo AS emp_no, e.CntryCd AS country_code,
           s.shift1from AS first_start, s.shift1To AS first_end, s.second_start, s.second_end,
           p.first_in, p.first_out, p.second_in, p.second_out,
           GREATEST(0, TIMESTAMPDIFF(MINUTE, p.first_in, p.first_out)) AS first_minutes,
           GREATEST(0, TIMESTAMPDIFF(MINUTE, p.second_in, p.second_out)) AS second_minutes,
           CASE WHEN s.shift1from IS NOT NULL AND s.shift1To IS NOT NULL THEN
               MOD(TIME_TO_SEC(TIME(s.shift1To)) - TIME_TO_SEC(TIME(s.shift1from)) + 86400, 86400) DIV 60
               + COALESCE(MOD(TIME_TO_SEC(TIME(s.second_end)) - TIME_TO_SEC(TIME(s.second_start)) + 86400, 86400) DIV 60, 0)
           END AS standard_minutes,
           a.permission_minutes, a.duty_minutes
    FROM ta_employee e
    LEFT JOIN shifts s ON s.EMPSEQ = e.EmpSeq
    LEFT JOIN punches p ON p.EMPSEQ = e.EmpSeq
    LEFT JOIN adjustments a ON a.EMPSEQ = e.EmpSeq
    WHERE e.Status = 'A';

    INSERT INTO ta_time_attend_summry (Cntrycd, TrntDate, EmpSeq, EmpNo, CreDate, CreBy)
    SELECT COALESCE(x.country_code, 1), p_date, x.emp_seq, x.emp_no, CURRENT_DATE, 'AttenDSummry'
    FROM tmp_ta_release_summary x
    WHERE NOT EXISTS (
        SELECT 1 FROM ta_time_attend_summry s WHERE s.TrntDate = p_date AND s.EmpSeq = x.emp_seq
    );

    UPDATE ta_time_attend_summry s JOIN tmp_ta_release_summary x ON s.EmpSeq = x.emp_seq
    SET s.Time01ShiftFrom = x.first_start, s.Time01ShiftTo = x.first_end,
        s.Time02ShiftFrom = x.second_start, s.Time02ShiftTo = x.second_end,
        s.Time01InTime = x.first_in, s.Time01OutTime = x.first_out,
        s.Time02InTime = x.second_in, s.Time02OutTime = x.second_out,
        s.Time01AttendHours = x.first_minutes, s.Time02AttendHours = x.second_minutes,
        s.TotWorkHours = x.standard_minutes,
        s.PermissionHours = x.permission_minutes, s.OutDutyHours = x.duty_minutes,
        s.TotAttendHours = COALESCE(x.first_minutes, 0) + COALESCE(x.second_minutes, 0)
                           + COALESCE(x.permission_minutes, 0) + COALESCE(x.duty_minutes, 0)
    WHERE s.TrntDate = p_date;

    DROP TEMPORARY TABLE tmp_ta_release_summary;
END ;;
DELIMITER ;
