package com.attendance.service;

import com.attendance.repository.TALeaveBalanceRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;

@Service
public class YearEndLeaveReview {
    private final JdbcTemplate jdbc;
    private final LeaveWorkflowService workflow;
    private final TALeaveBalanceRepository balances;
    private final LeaveService leave;

    public YearEndLeaveReview(JdbcTemplate jdbc, LeaveWorkflowService workflow,
                              TALeaveBalanceRepository balances, LeaveService leave) {
        this.jdbc = jdbc;
        this.workflow = workflow;
        this.balances = balances;
        this.leave = leave;
    }

    public record Row(int year, int employeeId, String number, String name, int sourceId, long sourceVersion,
                      Integer targetId, Long targetVersion, BigDecimal closing, BigDecimal opening,
                      BigDecimal difference, boolean automatic, BigDecimal pending, int returnsDue,
                      int heldFridays, String state) {}
    public record Decision(int year, int employeeId, int sourceId, long sourceVersion,
                           int targetId, long targetVersion, BigDecimal difference, String reason) {}

    public List<Row> list(int year) {
        return load(year, null);
    }

    private List<Row> load(int year, Integer employee) {
        int current = LocalDate.now(ZoneId.of("Asia/Kuwait")).getYear();
        if (year < 1900 || year > current) throw new IllegalArgumentException("Choose a current or past closing year.");
        return jdbc.query("""
                WITH outstanding AS (
                  SELECT a.EMPSEQ, a.LEAVE_TYPE_ID,
                         SUM(a.APPROVAL_STATUS = 'APPROVED') AS returns_due,
                         SUM(GREATEST(0, COALESCE(m.friday_count,0) - COALESCE(r.friday_credit,0))) AS held
                  FROM ta_leave_apply a
                  LEFT JOIN ta_leave_balance_movement m ON m.leave_app_id=a.LEAVE_APP_ID AND m.event_type='RESERVED'
                  LEFT JOIN ta_leave_balance_movement r ON r.leave_app_id=a.LEAVE_APP_ID AND r.event_type='RESUMPTION_APPROVED'
                  WHERE a.STATUS='A' AND a.APPROVAL_STATUS IN ('PENDING','APPROVED') AND YEAR(a.FROM_DATE)=?
                  GROUP BY a.EMPSEQ, a.LEAVE_TYPE_ID
                )
                SELECT b.EMPSEQ, e.EmpNo, e.EmpName, b.BALANCE_ID, b.ROW_VERSION,
                       n.BALANCE_ID AS target_id, n.ROW_VERSION AS target_version, n.AUTO_CARRY,
                       n.OPENING_BALANCE, n.ACCRUED_DAYS - n.USED_DAYS AS other_days,
                       GREATEST(0, LEAST(90, b.OPENING_BALANCE + b.ACCRUED_DAYS - b.USED_DAYS - b.PENDING_DAYS)) AS closing,
                       b.PENDING_DAYS, o.returns_due, o.held
                FROM ta_leave_balance b
                JOIN ta_leave_type t ON t.LEAVE_TYPE_ID=b.LEAVE_TYPE_ID AND t.LEAVE_CODE='ANNUAL'
                JOIN ta_employee e ON e.EmpSeq=b.EMPSEQ
                LEFT JOIN ta_leave_balance n ON n.EMPSEQ=b.EMPSEQ AND n.LEAVE_TYPE_ID=b.LEAVE_TYPE_ID
                   AND n.LEAVE_YEAR=b.LEAVE_YEAR+1 AND n.STATUS='A'
                LEFT JOIN outstanding o ON o.EMPSEQ=b.EMPSEQ AND o.LEAVE_TYPE_ID=b.LEAVE_TYPE_ID
                WHERE b.LEAVE_YEAR=? AND b.STATUS='A' AND (? IS NULL OR b.EMPSEQ=?)
                ORDER BY e.EmpNo
                """, (rs, index) -> {
            var closing = rs.getBigDecimal("closing");
            var opening = rs.getBigDecimal("OPENING_BALANCE");
            var difference = opening == null ? null : closing.subtract(opening);
            boolean automatic = rs.getBoolean("AUTO_CARRY");
            var pending = rs.getBigDecimal("PENDING_DAYS");
            int returns = rs.getInt("returns_due");
            int held = rs.getInt("held");
            String state = state(year < current, automatic, difference, pending, returns, held,
                    opening != null && closing.add(rs.getBigDecimal("other_days")).compareTo(LeaveService.KUWAIT_MAX_ACCUMULATION_DAYS) > 0);
            return new Row(year, rs.getInt("EMPSEQ"), rs.getString("EmpNo"), rs.getString("EmpName"),
                    rs.getInt("BALANCE_ID"), rs.getLong("ROW_VERSION"), rs.getObject("target_id", Integer.class),
                    rs.getObject("target_version", Long.class), closing, opening, difference, automatic, pending, returns, held, state);
        }, year, year, employee, employee);
    }

    static String state(boolean closed, boolean automatic, BigDecimal delta, BigDecimal pending,
                        int returns, int held, boolean exceedsCap) {
        if (pending.signum() != 0 || returns > 0 || held > 0) return "Awaiting leave decisions";
        if (delta == null) return "No opening yet";
        if (delta.signum() == 0) return "Matched";
        if (!automatic) return "Protected opening";
        if (!closed) return "Year in progress";
        if (exceedsCap) return "Check 90-day limit";
        return "Ready to review";
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void approve(Decision decision, String actor) {
        if (decision.reason() == null || decision.reason().isBlank() || decision.reason().length() > 350) {
            throw new IllegalArgumentException("Enter a review reason of up to 350 characters.");
        }
        workflow.lockEmployee(decision.employeeId());
        var rows = load(decision.year(), decision.employeeId());
        if (rows.size() != 1 || !matches(rows.getFirst(), decision)) {
            throw new IllegalStateException("This review has changed or is protected. Refresh and check the figures.");
        }
        Row row = rows.getFirst();
        var target = balances.findById(row.targetId()).orElseThrow();
        // Use the reviewed delta once. Other years and imported balances require a separate review.
        leave.updateCarriedOpening(target, row.opening().add(row.difference()), actor,
                "Year-end review " + row.year() + " (" + row.difference() + " days) - " + decision.reason().trim());
    }

    static boolean matches(Row row, Decision decision) {
        return "Ready to review".equals(row.state()) && row.sourceId() == decision.sourceId()
                && row.sourceVersion() == decision.sourceVersion() && Objects.equals(row.targetId(), decision.targetId())
                && Objects.equals(row.targetVersion(), decision.targetVersion()) && decision.difference() != null
                && row.difference().compareTo(decision.difference()) == 0;
    }
}
