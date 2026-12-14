package com.attendance.service;

import com.attendance.entity.TALeaveApply;
import com.attendance.entity.TALeaveBalance;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class LeaveBalanceHistory {
    private final JdbcTemplate jdbc;

    public LeaveBalanceHistory(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    record Balance(BigDecimal used, BigDecimal pending, BigDecimal available) {}
    public record Movement(long id, int applicationId, Integer documentNo, String leaveType, int year,
                           String event, LocalDate from, LocalDate to, LocalDate resumedOn,
                           int fridays, BigDecimal fridayCredit, BigDecimal requestedDays, BigDecimal actualDays,
                           Balance before, Balance after, String actor, LocalDateTime recordedAt) {}

    static Balance snapshot(TALeaveBalance balance) {
        return new Balance(balance.getUsedDays(), balance.getPendingDays(), balance.getBalanceDays());
    }

    long heldFridays(int appId) {
        return jdbc.query("""
                SELECT friday_count FROM ta_leave_balance_movement
                WHERE leave_app_id = ? AND event_type = 'RESERVED'
                """, (row, index) -> row.getLong(1), appId).stream().findFirst().orElse(0L);
    }

    void record(TALeaveApply app, String event, long fridays, long credit, Balance before,
                TALeaveBalance balance, String actor) {
        Balance after = snapshot(balance);
        jdbc.update("""
                INSERT INTO ta_leave_balance_movement
                    (leave_app_id, emp_seq, emp_no, leave_year, leave_type_id, event_type,
                     from_date, to_date, resumed_on, friday_count, friday_credit, requested_days, actual_days,
                     used_before, used_after, pending_before, pending_after, available_before, available_after, actor)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, app.getLeaveAppId(), app.getEmpSeq(), app.getEmpNo(), balance.getLeaveYear(),
                app.getLeaveTypeId(), event, HolidayService.calendarDate(app.getFromDate()),
                HolidayService.calendarDate(app.getToDate()),
                app.getResumptionDate() == null ? null : HolidayService.calendarDate(app.getResumptionDate()),
                fridays, credit, app.getTotalDays(), app.getActualDays(), before.used(), after.used(),
                before.pending(), after.pending(), before.available(), after.available(), actor);
    }

    public List<Movement> forEmployee(String employee, int year) {
        return jdbc.query("""
                SELECT m.*, a.DOCNO, t.LEAVE_NAME
                FROM ta_leave_balance_movement m
                LEFT JOIN ta_leave_apply a ON a.LEAVE_APP_ID = m.leave_app_id
                LEFT JOIN ta_leave_type t ON t.LEAVE_TYPE_ID = m.leave_type_id
                WHERE m.emp_no = ? AND m.leave_year = ?
                ORDER BY m.movement_id DESC
                """, (r, row) -> new Movement(r.getLong("movement_id"), r.getInt("leave_app_id"),
                r.getObject("DOCNO", Integer.class), r.getString("LEAVE_NAME"), r.getInt("leave_year"),
                r.getString("event_type"), r.getObject("from_date", LocalDate.class),
                r.getObject("to_date", LocalDate.class), r.getObject("resumed_on", LocalDate.class),
                r.getInt("friday_count"), r.getBigDecimal("friday_credit"), r.getBigDecimal("requested_days"),
                r.getBigDecimal("actual_days"),
                new Balance(r.getBigDecimal("used_before"), r.getBigDecimal("pending_before"), r.getBigDecimal("available_before")),
                new Balance(r.getBigDecimal("used_after"), r.getBigDecimal("pending_after"), r.getBigDecimal("available_after")),
                r.getString("actor"), r.getObject("recorded_at", LocalDateTime.class)), employee, year);
    }
}
