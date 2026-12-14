package com.attendance.service;

import com.attendance.entity.TALeaveBalance;
import com.attendance.repository.TAEmployeeRepository;
import com.attendance.repository.TALeaveBalanceRepository;
import com.attendance.security.UserPrincipal;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

import static java.math.BigDecimal.ZERO;

@Service
public class EmployeeLeaveStatement {
    private final JdbcTemplate jdbc;
    private final TALeaveBalanceRepository balances;
    private final TAEmployeeRepository employees;

    public EmployeeLeaveStatement(JdbcTemplate jdbc, TALeaveBalanceRepository balances, TAEmployeeRepository employees) {
        this.jdbc = jdbc;
        this.balances = balances;
        this.employees = employees;
    }

    public record Statement(String number, String name, int year, List<Account> accounts) {}
    public record Account(String code, String name, String arabicName, BigDecimal opening, BigDecimal accrued,
                          BigDecimal used, BigDecimal pending, BigDecimal available, boolean reconstructed,
                          List<Line> lines) {}
    public record Line(LocalDateTime at, String event, String month, Integer applicationId, Integer document,
                       LocalDate from, LocalDate to, BigDecimal used, BigDecimal pending, BigDecimal fridayCredit,
                       BigDecimal ignored, BigDecimal change, BigDecimal running) {}
    record Event(int type, LocalDateTime at, String event, String month, Integer applicationId, Integer document,
                 LocalDate from, LocalDate to, BigDecimal used, BigDecimal pending, BigDecimal fridayCredit,
                 BigDecimal ignored, BigDecimal change) {}

    @Transactional(readOnly = true)
    public Statement forEmployee(UserPrincipal user, String requested, int year) {
        String number = requested == null || requested.isBlank() ? user.getEmpNo() : requested.trim();
        if (number == null || number.isBlank() || (!user.isAdminRole() && !number.equals(user.getEmpNo()))) {
            throw new AccessDeniedException("Only your own statement is available.");
        }
        if (year < 1900 || year > 9999) throw new IllegalArgumentException("Invalid leave year.");
        var employee = employees.findByEmpNo(number).orElseThrow(() -> new IllegalArgumentException("Employee not found."));
        int id = employee.getEmpSeq();
        var accounts = balances.findByEmpSeqAndLeaveYearAndStatus(id, year, "A");
        List<Event> events = new ArrayList<>();
        // Accrual log snapshots exclude reservations and older snapshots included entitlement.
        // Only use the net credit, never a historical snapshot as today's available balance.
        events.addAll(jdbc.query("""
                SELECT LEAVE_TYPE_ID, CRE_DT, ACCRUAL_TYPE, ACCRUAL_MONTH, DAYS_IGNORED_ABOVE_90, DAYS_CREDITED
                FROM ta_leave_accrual_log WHERE EMPSEQ=? AND LEAVE_YEAR=? ORDER BY ACCRUAL_ID
                """, (r, i) -> new Event(r.getInt("LEAVE_TYPE_ID"), r.getObject("CRE_DT", LocalDateTime.class),
                r.getString("ACCRUAL_TYPE"), r.getString("ACCRUAL_MONTH"), null, null, null, null,
                ZERO, ZERO, ZERO, r.getBigDecimal("DAYS_IGNORED_ABOVE_90"), r.getBigDecimal("DAYS_CREDITED")), id, year));
        events.addAll(jdbc.query("""
                SELECT m.*, a.DOCNO FROM ta_leave_balance_movement m
                LEFT JOIN ta_leave_apply a ON a.LEAVE_APP_ID=m.leave_app_id
                WHERE m.emp_seq=? AND m.leave_year=? ORDER BY m.movement_id
                """, (r, i) -> new Event(r.getInt("leave_type_id"), r.getObject("recorded_at", LocalDateTime.class),
                r.getString("event_type"), null, r.getInt("leave_app_id"), r.getObject("DOCNO", Integer.class),
                r.getObject("from_date", LocalDate.class), r.getObject("to_date", LocalDate.class),
                r.getBigDecimal("used_after").subtract(r.getBigDecimal("used_before")),
                r.getBigDecimal("pending_after").subtract(r.getBigDecimal("pending_before")),
                r.getBigDecimal("friday_credit"), ZERO,
                r.getBigDecimal("available_after").subtract(r.getBigDecimal("available_before"))), id, year));
        // Requests predating movement tracking have no reservation entry. Use the original
        // charge if a later recorded return already accounts for the difference.
        events.addAll(jdbc.query("""
                SELECT a.LEAVE_TYPE_ID, a.LEAVE_APP_ID, a.DOCNO, a.FROM_DATE, a.TO_DATE, a.CRE_DT,
                    a.APPROVAL_STATUS, a.TOTAL_DAYS, a.ACTUAL_DAYS,
                    EXISTS(SELECT 1 FROM ta_leave_balance_movement m
                    WHERE m.leave_app_id=a.LEAVE_APP_ID AND m.event_type IN ('APPROVED','REJECTED','CANCELLED')) AS has_decision,
                    EXISTS(SELECT 1 FROM ta_leave_balance_movement m
                    WHERE m.leave_app_id=a.LEAVE_APP_ID AND m.event_type='RESUMPTION_APPROVED') AS has_return
                FROM ta_leave_apply a WHERE a.EMPSEQ=? AND YEAR(a.FROM_DATE)=? AND a.STATUS='A'
                  AND NOT EXISTS(SELECT 1 FROM ta_leave_balance_movement m
                      WHERE m.leave_app_id=a.LEAVE_APP_ID AND m.event_type='RESERVED')
                ORDER BY a.LEAVE_APP_ID
                """, (r, i) -> {
            // A tracked decision already transferred or released a legacy reservation.
            var status = r.getBoolean("has_decision") ? "PENDING" : r.getString("APPROVAL_STATUS");
            var total = Objects.requireNonNullElse(r.getBigDecimal("TOTAL_DAYS"), ZERO);
            var used = switch (Objects.toString(status, "")) {
                case "RESUMED" -> r.getBoolean("has_return") ? total : Objects.requireNonNullElse(r.getBigDecimal("ACTUAL_DAYS"), total);
                case "APPROVED" -> total;
                default -> ZERO;
            };
            var pending = "PENDING".equals(status) ? total : ZERO;
            return new Event(r.getInt("LEAVE_TYPE_ID"), r.getObject("CRE_DT", LocalDateTime.class),
                    "Earlier request", null, r.getInt("LEAVE_APP_ID"), r.getObject("DOCNO", Integer.class),
                    r.getObject("FROM_DATE", LocalDate.class), r.getObject("TO_DATE", LocalDate.class),
                    used, pending, ZERO, ZERO, used.add(pending).negate());
        }, id, year));
        events.sort(Comparator.comparing(Event::at, Comparator.nullsFirst(Comparator.naturalOrder())));
        return new Statement(employee.getEmpNo(), employee.getEmpName(), year, accounts.stream()
                .sorted(Comparator.comparing(TALeaveBalance::getLeaveCode))
                .map(b -> account(b, events.stream().filter(e -> e.type() == b.getLeaveTypeId()).toList())).toList());
    }

    static Account account(TALeaveBalance balance, List<Event> events) {
        BigDecimal available = balance.getBalanceDays();
        BigDecimal initial = available.subtract(events.stream().map(Event::change).reduce(ZERO, BigDecimal::add));
        BigDecimal opening = balance.usesAnnualAccrual() ? balance.getOpeningBalance()
                : balance.accumulatedDays().add(Objects.requireNonNullElse(balance.getUsedDays(), ZERO));
        opening = Objects.requireNonNullElse(opening, ZERO);
        boolean reconstructed = events.stream().anyMatch(e -> "Earlier request".equals(e.event()));
        if (events.stream().noneMatch(e -> Set.of("INITIAL_SETUP","MANUAL_ADJUST","CARRY_FORWARD").contains(e.event()))
                && initial.compareTo(opening) != 0) reconstructed = true;
        var lines = new ArrayList<Line>();
        lines.add(new Line(null, "Starting balance", null, null, null, null, null, ZERO, ZERO, ZERO, ZERO, ZERO, initial));
        BigDecimal running = initial;
        for (var e : events) {
            running = running.add(e.change());
            lines.add(new Line(e.at(), e.event(), e.month(), e.applicationId(), e.document(), e.from(), e.to(),
                    e.used(), e.pending(), e.fridayCredit(), e.ignored(), e.change(), running));
        }
        return new Account(balance.getLeaveCode(), balance.getLeaveName(), balance.getLeaveType().getLeaveNameAr(),
                opening, balance.usesAnnualAccrual() ? balance.getAccruedDays() : ZERO, balance.getUsedDays(),
                balance.getPendingDays(), available, reconstructed, lines);
    }
}
