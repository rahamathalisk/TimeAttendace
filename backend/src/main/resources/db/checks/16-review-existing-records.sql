-- Optional read-only review after migration 16. Differences may be intentional.
-- Run against a restored copy first. Review before making any adjustment.

-- Compare the annual closing amount available to carry with next year's opening.
WITH annual AS (
    SELECT b.EMPNO, b.LEAVE_YEAR, b.OPENING_BALANCE, b.AUTO_CARRY, b.EMPSEQ, b.LEAVE_TYPE_ID,
           GREATEST(0, LEAST(90, b.OPENING_BALANCE + b.ACCRUED_DAYS - b.USED_DAYS - b.PENDING_DAYS)) AS closing
    FROM ta_leave_balance b JOIN ta_leave_type t ON t.LEAVE_TYPE_ID = b.LEAVE_TYPE_ID
    WHERE t.LEAVE_CODE = 'ANNUAL' AND b.STATUS = 'A'
)
SELECT n.EMPNO, n.LEAVE_YEAR, n.AUTO_CARRY, p.closing AS previous_available,
       n.OPENING_BALANCE, p.closing - n.OPENING_BALANCE AS difference
FROM annual n JOIN annual p ON p.EMPSEQ = n.EMPSEQ AND p.LEAVE_TYPE_ID = n.LEAVE_TYPE_ID
    AND p.LEAVE_YEAR = n.LEAVE_YEAR - 1
WHERE n.OPENING_BALANCE <> p.closing ORDER BY n.EMPNO, n.LEAVE_YEAR;

-- A reserved Friday is still held until final resumption. Older requests without a
-- RESERVED entry never held Fridays and must not be given a second credit.
SELECT a.EMPNO, a.DOCNO, a.FROM_DATE, a.TO_DATE, a.RESUMPTION_STATUS,
       m.friday_count AS held, COALESCE(r.friday_credit, 0) AS released
FROM ta_leave_apply a JOIN ta_leave_balance_movement m ON m.leave_app_id = a.LEAVE_APP_ID
    AND m.event_type = 'RESERVED'
LEFT JOIN ta_leave_balance_movement r ON r.leave_app_id = a.LEAVE_APP_ID
    AND r.event_type = 'RESUMPTION_APPROVED'
WHERE a.STATUS = 'A' AND a.APPROVAL_STATUS IN ('APPROVED', 'RESUMED')
  AND m.friday_count > COALESCE(r.friday_credit, 0)
ORDER BY a.EMPNO, a.FROM_DATE;

-- Review historical approvals whose adjustment was removed before reversal tracking.
SELECT r.request_id, r.employee_id, r.punch_date, r.punch_time, r.direction, r.adjustment_doc_no
FROM ta_punch_correction_request r
LEFT JOIN ta_time_attend_entry e ON e.DOCNO = r.adjustment_doc_no AND e.EMPSEQ = r.employee_id
    AND e.STATUS = 'A'
WHERE r.request_status = 'APPROVED' AND r.adjustment_doc_no IS NOT NULL
  AND r.reversed_at_utc IS NULL AND e.DOCNO IS NULL
ORDER BY r.employee_id, r.punch_date;
