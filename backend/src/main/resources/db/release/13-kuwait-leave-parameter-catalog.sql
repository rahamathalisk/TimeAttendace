-- Apply after 10-leave-accrual-rate.sql. Use a UTF-8 connection.
-- Keep existing leave policy IDs, balances, historical requests and parameter rows.
SET NAMES utf8mb4;
START TRANSACTION;

INSERT INTO ta_leave_type (
    CNTRYCD, LEAVE_CODE, LEAVE_NAME, LEAVE_NAME_AR, MAX_DAYS_PER_YEAR, MONTHLY_ACCRUAL_DAYS,
    IS_PAID, REQUIRES_ATTACHMENT, ALLOW_HALF_DAY, STATUS, CRE_BY, CRE_DT
)
SELECT 1, seed.code, seed.name_en, seed.name_ar, 0, 0,
       seed.paid, seed.evidence, 'N', 'A', 'RELEASE', CURRENT_TIMESTAMP
FROM (
    SELECT 'SICK' AS code, 'Sick Leave' AS name_en, 'إجازة مرضية' AS name_ar, 'Y' AS paid, 'Y' AS evidence
    UNION ALL SELECT 'MATERNITY', 'Maternity Leave', 'إجازة وضع', 'Y', 'Y'
    UNION ALL SELECT 'MAT_EXT', 'Extended Maternity Leave', 'إجازة أمومة ممتدة', 'Y', 'Y'
    UNION ALL SELECT 'CHILDCARE', 'Unpaid Childcare Leave', 'إجازة رعاية طفل دون أجر', 'N', 'N'
    UNION ALL SELECT 'STUDY', 'Study Leave', 'إجازة دراسية', 'Y', 'N'
    UNION ALL SELECT 'HAJJ', 'Hajj Leave', 'إجازة حج', 'Y', 'N'
    UNION ALL SELECT 'BEREAVE', 'Bereavement Leave', 'إجازة وفاة قريب', 'Y', 'N'
    UNION ALL SELECT 'WIDOW_M', 'Widowhood Leave (Iddah)', 'إجازة عدة للعاملة المسلمة', 'Y', 'N'
    UNION ALL SELECT 'WIDOW_NM', 'Widowhood Leave (Non-Muslim)', 'إجازة وفاة الزوج لغير المسلمة', 'Y', 'N'
    UNION ALL SELECT 'LABOUR_EVT', 'Labour Conference and Social Gathering Leave', 'إجازة المؤتمرات والتجمعات العمالية', 'Y', 'N'
    UNION ALL SELECT 'HOL_COMP', 'Public Holiday Substitute Day', 'يوم بديل عن العمل في عطلة رسمية', 'Y', 'N'
    UNION ALL SELECT 'DIS_PREG', 'Special Pregnancy Leave (Disability)', 'إجازة حمل خاصة للعاملة ذات الإعاقة', 'Y', 'Y'
    UNION ALL SELECT 'DIS_CARE', 'Postnatal Care Leave (Disability)', 'إجازة رعاية أمومة للعاملة ذات الإعاقة', 'Y', 'Y'
) AS seed
WHERE NOT EXISTS (
    SELECT 1 FROM ta_leave_type AS existing
    WHERE existing.CNTRYCD = 1 AND existing.LEAVE_CODE = seed.code
);

INSERT INTO ta_paramtr (CNTRYCD, RECDID, PARMCD, LNG_DESC, LNG_DESC1, STATUS, CRE_BY, CRE_DT)
SELECT 1, 'LVTY', '999', 'Leave Type', 'نوع الإجازة', 'A', 'RELEASE', CURRENT_TIMESTAMP
WHERE NOT EXISTS (
    SELECT 1 FROM ta_paramtr WHERE CNTRYCD = 1 AND RECDID = 'LVTY' AND PARMCD = '999'
);

-- Allocate unused three-character parameter codes. STRING1 links to the existing leave policy code.
INSERT INTO ta_paramtr (CNTRYCD, RECDID, PARMCD, LNG_DESC, LNG_DESC1, STRING1, STATUS, CRE_BY, CRE_DT)
WITH RECURSIVE numbers (number) AS (
    SELECT 1 UNION ALL SELECT number + 1 FROM numbers WHERE number < 998
), free_codes AS (
    SELECT LPAD(number, 3, '0') AS code, ROW_NUMBER() OVER (ORDER BY number) AS slot
    FROM numbers
    WHERE NOT EXISTS (
        SELECT 1 FROM ta_paramtr AS p
        WHERE p.CNTRYCD = 1 AND p.RECDID = 'LVTY' AND p.PARMCD = LPAD(number, 3, '0')
    )
), leave_codes AS (
    SELECT MIN(LEAVE_TYPE_ID) AS leave_type_id
    FROM ta_leave_type
    WHERE CNTRYCD = 1
    GROUP BY LEAVE_CODE
), missing_entries AS (
    SELECT t.LEAVE_CODE, t.LEAVE_NAME, t.LEAVE_NAME_AR, t.STATUS,
           ROW_NUMBER() OVER (ORDER BY t.LEAVE_TYPE_ID) AS slot
    FROM leave_codes AS codes INNER JOIN ta_leave_type AS t ON t.LEAVE_TYPE_ID = codes.leave_type_id
    WHERE NOT EXISTS (
        SELECT 1 FROM ta_paramtr AS p
        WHERE p.CNTRYCD = 1 AND p.RECDID = 'LVTY' AND p.PARMCD <> '999'
          AND UPPER(TRIM(p.STRING1)) = UPPER(TRIM(t.LEAVE_CODE))
    )
)
SELECT 1, 'LVTY', free_codes.code, missing_entries.LEAVE_NAME, LEFT(missing_entries.LEAVE_NAME_AR, 40),
       missing_entries.LEAVE_CODE, missing_entries.STATUS, 'RELEASE', CURRENT_TIMESTAMP
FROM missing_entries INNER JOIN free_codes ON free_codes.slot = missing_entries.slot;

-- Older Annual and Unpaid policy rows may have no Arabic label. Fill only blank master labels.
UPDATE ta_paramtr
SET LNG_DESC1 = CASE UPPER(TRIM(STRING1))
    WHEN 'ANNUAL' THEN 'إجازة سنوية'
    WHEN 'UNPAID' THEN 'إجازة دون راتب'
END
WHERE CNTRYCD = 1 AND RECDID = 'LVTY' AND PARMCD <> '999'
  AND UPPER(TRIM(STRING1)) IN ('ANNUAL', 'UNPAID')
  AND (LNG_DESC1 IS NULL OR TRIM(LNG_DESC1) = '');

COMMIT;
