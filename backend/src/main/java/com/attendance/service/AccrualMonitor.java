package com.attendance.service;

import com.attendance.entity.TALeaveType;
import com.attendance.repository.TALeaveTypeRepository;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.*;
import java.util.*;
import java.util.stream.IntStream;

import static java.math.BigDecimal.ZERO;

@Service
public class AccrualMonitor {
    private static final ZoneId KUWAIT = ZoneId.of("Asia/Kuwait");
    private final JdbcTemplate jdbc;
    private final LeaveService leave;
    private final TALeaveTypeRepository types;
    private final LeaveWorkflowService workflow;
    private final TransactionTemplate posting;

    public AccrualMonitor(JdbcTemplate jdbc, LeaveService leave, TALeaveTypeRepository types,
                          LeaveWorkflowService workflow, PlatformTransactionManager transactions) {
        this.jdbc = jdbc;
        this.leave = leave;
        this.types = types;
        this.workflow = workflow;
        posting = new TransactionTemplate(transactions);
        posting.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    public record Person(int id, String number, String name, String reason, boolean eligible, boolean posted,
                         BigDecimal before, BigDecimal credit, BigDecimal ignored, BigDecimal after) {}
    public record Month(String month, String status, int posted, int outstanding) {}
    public record Attempt(String source, String result, String actor, Instant recorded, int processed) {}
    public record Preview(String month, BigDecimal rate, int outstanding, BigDecimal credit, BigDecimal ignored,
                          String token, List<Person> people, List<Month> months, List<Attempt> runs,
                          LeaveService.AccrualSchedule schedule) {}
    record Staff(int id, String number, String name, boolean active, LocalDate joined, LocalDate ended,
                 BigDecimal amount, BigDecimal pending, String lastMonth, long version) {}
    private record Batch(List<Person> people, String token, int count, BigDecimal credit, BigDecimal ignored) {}

    static YearMonth period(String value) {
        if (value == null || !value.matches("[1-9][0-9]{3}-(0[1-9]|1[0-2])")
                || YearMonth.parse(value).isAfter(YearMonth.now(KUWAIT))) {
            throw new IllegalArgumentException("Choose the current month or a past month.");
        }
        return YearMonth.parse(value);
    }

    static Person estimate(Staff emp, YearMonth month, BigDecimal rate, boolean recorded) {
        boolean posted = recorded || month.toString().equals(emp.lastMonth());
        String reason = null;
        if (posted) reason = "Already posted";
        else if (!emp.active()) reason = "Inactive employee";
        else if (emp.joined() != null && emp.joined().isAfter(month.atEndOfMonth())) reason = "Joined later";
        else if (emp.ended() != null && emp.ended().isBefore(month.atDay(1))) reason = "Employment ended";
        boolean eligible = reason == null;
        BigDecimal cap = LeaveService.KUWAIT_MAX_ACCUMULATION_DAYS;
        BigDecimal credit = eligible ? rate.min(cap.subtract(emp.amount()).max(ZERO)) : ZERO;
        BigDecimal ignored = eligible ? rate.subtract(credit) : ZERO;
        if (eligible) reason = credit.signum() == 0 ? "At 90-day limit" : ignored.signum() > 0 ? "Partly capped" : "Ready to post";
        var before = emp.amount().subtract(emp.pending()).min(cap);
        return new Person(emp.id(), emp.number(), emp.name(), reason, eligible, posted, before, credit, ignored,
                emp.amount().add(credit).subtract(emp.pending()).min(cap));
    }

    private List<Staff> roster(int type, int year) {
        return jdbc.query("""
                SELECT e.EmpSeq, e.EmpNo, e.EmpName, e.Status, e.Doj, e.TerminateDate,
                  COALESCE(b.OPENING_BALANCE + b.ACCRUED_DAYS - b.USED_DAYS,
                    GREATEST(0, LEAST(90, p.OPENING_BALANCE + p.ACCRUED_DAYS - p.USED_DAYS - p.PENDING_DAYS)), 0),
                  COALESCE(b.PENDING_DAYS,0), b.LAST_ACCRUAL_MONTH, COALESCE(b.ROW_VERSION,-1)
                FROM ta_employee e
                LEFT JOIN ta_leave_balance b ON b.EMPSEQ=e.EmpSeq AND b.LEAVE_TYPE_ID=? AND b.LEAVE_YEAR=? AND b.STATUS='A'
                LEFT JOIN ta_leave_balance p ON p.EMPSEQ=e.EmpSeq AND p.LEAVE_TYPE_ID=? AND p.LEAVE_YEAR=? AND p.STATUS='A'
                ORDER BY e.EmpSeq
                """, (r, i) -> new Staff(r.getInt(1), r.getString(2), r.getString(3), "A".equalsIgnoreCase(r.getString(4)),
                r.getObject(5,LocalDate.class), r.getObject(6,LocalDate.class), r.getBigDecimal(7),
                r.getBigDecimal(8), r.getString(9), r.getLong(10)), type, year, type, year-1);
    }

    private Map<String,Set<Integer>> credits(int type, int year) {
        Map<String,Set<Integer>> posted = new HashMap<>();
        jdbc.query("""
                SELECT ACCRUAL_MONTH, EMPSEQ FROM ta_leave_accrual_log
                WHERE LEAVE_TYPE_ID=? AND ACCRUAL_TYPE='MONTHLY_ACCRUAL' AND ACCRUAL_MONTH BETWEEN ? AND ?
                """, r -> { posted.computeIfAbsent(r.getString(1), k -> new HashSet<>()).add(r.getInt(2)); },
                type, year+"-01", year+"-12");
        return posted;
    }

    private Batch batch(int type, YearMonth month, BigDecimal rate, List<Staff> staff, Set<Integer> credited) {
        var people = new ArrayList<Person>();
        var fingerprint = new StringBuilder().append(type).append('|').append(month).append('|').append(rate);
        BigDecimal credit = ZERO, ignored = ZERO;
        int count = 0;
        for (var person : staff) {
            var row = estimate(person, month, rate, credited.contains(person.id()));
            people.add(row);
            if (!row.eligible()) continue;
            count++;
            credit = credit.add(row.credit());
            ignored = ignored.add(row.ignored());
            fingerprint.append('|').append(person.id()).append('/').append(person.version()).append('/')
                    .append(person.amount()).append('/').append(person.pending());
        }
        try {
            var digest = MessageDigest.getInstance("SHA-256").digest(fingerprint.toString().getBytes(StandardCharsets.UTF_8));
            return new Batch(people, HexFormat.of().formatHex(digest), count, credit, ignored);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    @Transactional(readOnly = true)
    public Preview preview(String value) {
        var month = period(value);
        int year = month.getYear();
        var annual = types.findByStatus("A").stream().filter(t -> "ANNUAL".equalsIgnoreCase(t.getLeaveCode()))
                .min(Comparator.comparing(TALeaveType::getLeaveTypeId))
                .orElseThrow(() -> new IllegalArgumentException("Configure an active annual leave type before running accrual."));
        int type = annual.getLeaveTypeId();
        var rate = leave.monthlyAccrualDays(annual);
        var staff = roster(type, year);
        var posted = credits(type, year);
        var selected = batch(type, month, rate, staff, posted.getOrDefault(value, Set.of()));
        Map<String,String> latest = new HashMap<>();
        jdbc.query("""
                SELECT accrual_month, result FROM ta_leave_accrual_run
                WHERE accrual_month BETWEEN ? AND ? ORDER BY run_id
                """, r -> { latest.put(r.getString(1), r.getString(2)); }, year+"-01", year+"-12");
        var attempts = jdbc.query("""
                SELECT run_source, result, actor, recorded_at_utc, processed_employees
                FROM ta_leave_accrual_run WHERE accrual_month=? ORDER BY run_id DESC LIMIT 20
                """, (r, i) -> new Attempt(r.getString(1), r.getString(2), r.getString(3),
                r.getObject(4, LocalDateTime.class).toInstant(ZoneOffset.UTC), r.getInt(5)), value);
        var now = YearMonth.now(KUWAIT);
        var months = IntStream.rangeClosed(1, year == now.getYear() ? now.getMonthValue() : 12).mapToObj(n -> {
            var key = YearMonth.of(year,n);
            var ids = posted.getOrDefault(key.toString(), Set.of());
            int done = 0, due = 0;
            for (var emp : staff) {
                var person = estimate(emp, key, rate, ids.contains(emp.id()));
                if (person.posted()) done++;
                if (person.eligible()) due++;
            }
            String result = latest.get(key.toString());
            String status = "FAILED".equals(result) || "CONFIGURATION".equals(result) ? "Failed"
                    : due == 0 ? (done == 0 ? "No eligible staff" : "Complete")
                    : done > 0 ? "Partial" : key.equals(now) ? "Due" : "No posting recorded";
            return new Month(key.toString(), status, done, due);
        }).toList();
        return new Preview(value, rate, selected.count(), selected.credit(), selected.ignored(), selected.token(),
                selected.people(), months, attempts, leave.accrualSchedule());
    }

    @Scheduled(cron = "${leave.accrual.monthly-cron:-}", zone = "Asia/Kuwait")
    @Scheduled(cron = "${leave.accrual.daily-cron:-}", zone = "Asia/Kuwait")
    public void scheduled() {
        execute("SYSTEM_AUTO", null, null, true);
    }

    public Map<String,Object> manual(String actor, String month, String token) {
        return execute(actor, month, token, false);
    }

    private Map<String,Object> execute(String actor, String value, String token, boolean automatic) {
        YearMonth month = value == null ? YearMonth.now(KUWAIT) : period(value);
        String source = automatic ? "AUTOMATIC" : "MANUAL";
        try {
            return posting.execute(transaction -> {
                int expected = -1;
                if (token != null) {
                    // Acquire the scheduler's lock first, then recheck every affected balance under its employee lock.
                    var annual = types.findFirstByLeaveCodeIgnoreCaseAndStatusOrderByLeaveTypeIdAsc("ANNUAL","A")
                            .orElseThrow(AccrualMonitor::changed);
                    var initial = inspect(annual, month);
                    if (initial.count() == 0 || !initial.token().equals(token)) throw changed();
                    expected = initial.count();
                    initial.people().stream().filter(Person::eligible).forEach(row -> workflow.lockEmployee(row.id()));
                    if (!inspect(annual, month).token().equals(token)) throw changed();
                }
                var result = leave.runMonthlyLeaveAccrual(actor, month.toString());
                boolean missing = Boolean.TRUE.equals(result.get("configurationRequired"));
                int count = (Integer) result.get("processedEmployees");
                if (token != null && count != expected) throw changed();
                if (automatic && !missing) leave.recordScheduledRun(result);
                log(month, actor, source, missing ? "CONFIGURATION" : "COMPLETED", count);
                return result;
            });
        } catch (ResponseStatusException changed) {
            throw changed;
        } catch (RuntimeException failure) {
            // This write occurs after rollback, so it cannot commit any failed credits.
            try {
                log(month, actor, source, "FAILED", 0);
            } catch (RuntimeException loggingFailure) {
                failure.addSuppressed(loggingFailure);
            }
            throw failure;
        }
    }

    private Batch inspect(TALeaveType annual, YearMonth month) {
        int type = annual.getLeaveTypeId();
        return batch(type, month, leave.monthlyAccrualDays(annual), roster(type, month.getYear()),
                credits(type, month.getYear()).getOrDefault(month.toString(), Set.of()));
    }

    private static ResponseStatusException changed() {
        return new ResponseStatusException(HttpStatus.CONFLICT, "Refresh the accrual preview before posting.");
    }

    private void log(YearMonth month, String actor, String source, String result, int processed) {
        jdbc.update("""
                INSERT INTO ta_leave_accrual_run
                  (accrual_month, actor, run_source, result, processed_employees, recorded_at_utc)
                VALUES (?, ?, ?, ?, ?, UTC_TIMESTAMP(6))
                """, month.toString(), actor, source, result, processed);
    }
}
