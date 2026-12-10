package com.attendance.service;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

@Service
public class LiveAttendanceReport {
    private static final ZoneId KUWAIT = ZoneId.of("Asia/Kuwait");
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");
    private static final int MAX_DAYS = 366;

    public enum Type { DETAIL, SHORTAGE }

    public record Employee(int id, String number, String name, String company, String department,
                           String jobTitle, String grade, LocalDate joined, LocalDate terminated) {}
    public record Day(LocalDate date, String shift, String inTime, String outTime, String firstOut, String secondIn,
                      String secondOut, String inLocation, String outLocation, int scheduled, int attended,
                      int late, int authorized, int shortage, String status, String outageCause, String remarks,
                      List<ApprovedCorrection> approvedCorrections) {}
    public record ApprovedCorrection(String direction, String time) {}
    public record Totals(int scheduled, int attended, int late, int authorized, int shortage) {}
    public record EmployeeReport(Employee employee, List<Day> days, Totals totals) {}
    public record Report(Type type, LocalDate from, LocalDate to, List<EmployeeReport> employees, Totals totals) {}

    private record EmployeeDay(Integer employeeId, LocalDate date) {}
    private record Punch(LocalDateTime time, int type, String location) {}
    private record Interval(LocalDateTime from, LocalDateTime to) {}
    private record Shift(LocalDate effective, LocalTime start, LocalTime end,
                         LocalTime secondStart, LocalTime secondEnd, int grace) {}
    private record Leave(LocalDate from, LocalDate to, String code, boolean halfDay) {}
    private record PunchPair(Punch in, Punch out) {
        Interval interval() {
            return in != null && out != null && out.time().isAfter(in.time()) ? new Interval(in.time(), out.time()) : null;
        }
        boolean incomplete() { return (in != null || out != null) && interval() == null; }
    }

    private final NamedParameterJdbcTemplate jdbc;
    private final HolidayService holidays;
    private final AttendanceOutageService outages;

    public LiveAttendanceReport(NamedParameterJdbcTemplate jdbc, HolidayService holidays, AttendanceOutageService outages) {
        this.jdbc = jdbc;
        this.holidays = holidays;
        this.outages = outages;
    }

    @Transactional(readOnly = true)
    public Report generate(Type type, String employeeNo, Integer department, Integer location, String grade,
                           Date start, Date end) {
        LocalDateTime now = LocalDateTime.now(KUWAIT);
        LocalDate today = now.toLocalDate();
        LocalDate to = end == null ? today : asDay(end);
        LocalDate from = start == null ? to.minusDays(30) : asDay(start);
        long days = ChronoUnit.DAYS.between(from, to) + 1;
        if (days < 1 || days > MAX_DAYS) {
            throw new IllegalArgumentException("Choose a date range from 1 to 366 days.");
        }
        var filters = new MapSqlParameterSource()
                .addValue("from", from).addValue("to", to)
                .addValue("emp", employeeNo).addValue("dept", department).addValue("loc", location)
                .addValue("grade", grade == null || grade.isBlank() || "A".equalsIgnoreCase(grade) ? null : grade);
        List<Employee> employees = jdbc.query("""
                SELECT e.EmpSeq, e.EmpNo, e.EmpName, c.CompName, d.DeptName,
                       COALESCE(p.LNG_DESC, e.DesigCode) AS JobTitle, e.JrsrInd, e.Doj, e.TerminateDate
                FROM ta_employee e
                LEFT JOIN ta_company c ON c.CompCd = e.CompCode
                LEFT JOIN ta_department d ON d.DeptCode = e.DeptCode
                LEFT JOIN ta_paramtr p ON p.CNTRYCD = e.CntryCd AND p.RECDID = 'DESG' AND p.PARMCD = e.DesigCode
                WHERE (:emp IS NULL OR e.EmpNo = :emp) AND (:dept IS NULL OR e.DeptCode = :dept)
                  AND (:loc IS NULL OR e.LocCode = :loc) AND (:grade IS NULL OR e.JrsrInd = :grade)
                  AND (e.Doj IS NULL OR e.Doj <= :to)
                  AND (e.TerminateDate IS NULL OR e.TerminateDate >= :from)
                  AND (e.Status = 'A' OR e.TerminateDate IS NOT NULL OR :emp IS NOT NULL)
                ORDER BY e.EmpNo, e.EmpSeq
                """, filters, (rs, index) -> new Employee(rs.getInt(1), rs.getString(2), rs.getString(3),
                rs.getString(4), rs.getString(5), rs.getString(6),
                "S".equalsIgnoreCase(rs.getString(7)) ? "Senior" : "J".equalsIgnoreCase(rs.getString(7)) ? "Junior" : "",
                date(rs, 8), date(rs, 9)));
        if (employees.isEmpty()) return new Report(type, from, to, List.of(), sum(List.of()));
        List<Integer> employeeIds = employees.stream().map(Employee::id).toList();
        filters.addValue("ids", employeeIds);

        Map<Integer, List<Shift>> shifts = new HashMap<>();
        jdbc.query("""
                SELECT EMPSEQ, EffectiveFrom, TIME(shift1from), TIME(shift1To), TIME(shift2from),
                       TIME(shift2To), graceInTime, 1 AS current_shift, ShiftId, ShiftId AS revision_id
                FROM ta_shift WHERE EMPSEQ IN (:ids) AND (EffectiveFrom IS NULL OR EffectiveFrom <= :to)
                UNION ALL
                SELECT EMPSEQ, EffectiveFrom, TIME(shift1from), TIME(shift1To), TIME(shift2from),
                       TIME(shift2To), graceInTime, 0, ShiftId, LogID
                FROM ta_shift_log WHERE EMPSEQ IN (:ids) AND (EffectiveFrom IS NULL OR EffectiveFrom <= :to)
                ORDER BY EffectiveFrom DESC, current_shift DESC, ShiftId DESC, revision_id DESC
                """, filters, rs -> {
            add(shifts, rs.getInt(1), new Shift(date(rs, 2), time(rs, 3), time(rs, 4),
                    time(rs, 5), time(rs, 6), rs.getInt(7)));
        });

        Map<EmployeeDay, List<Punch>> punches = new HashMap<>();
        jdbc.query("""
                SELECT p.EMPSEQ, p.TRNT_DT, p.TRNT_TIME, p.TRNT_TYPE,
                       COALESCE(NULLIF(p.LOCATION_NAME, ''), NULLIF(p.GEO_LOCATION, ''), l.LocDesc, p.GEO_LOC_ADD)
                FROM ta_time_attend_data p LEFT JOIN ta_location l ON l.LocCode = p.LOCATION
                WHERE p.EMPSEQ IN (:ids) AND p.TRNT_DT BETWEEN :from AND :to
                  AND p.TRNT_TYPE IN (1, 2) AND (p.TASTATUS IS NULL OR p.TASTATUS <> 'D')
                UNION ALL
                SELECT e.EMPSEQ, e.TRNT_DT, e.TRNT_TIME, CAST(e.TRNT_TYPE AS UNSIGNED), e.WORK_LOCATION
                FROM ta_time_attend_entry e WHERE e.EMPSEQ IN (:ids)
                  AND e.TRNT_DT BETWEEN :from AND :to AND e.STATUS = 'A'
                  AND e.TRNT_TYPE IN ('1', '2') AND e.TRNT_TIME IS NOT NULL
                UNION ALL
                SELECT r.employee_id, r.punch_date, TIMESTAMP(r.punch_date, r.punch_time),
                       IF(r.direction = 'IN', 1, 2), NULL
                FROM ta_punch_correction_request r
                WHERE r.request_status = 'APPROVED' AND r.adjustment_doc_no IS NULL
                  AND r.employee_id IN (:ids) AND r.punch_date BETWEEN :from AND :to
                  AND NOT EXISTS (
                      SELECT 1 FROM ta_time_attend_data p
                      WHERE p.EMPSEQ = r.employee_id AND p.TRNT_DT = r.punch_date
                        AND p.TRNT_TIME = TIMESTAMP(r.punch_date, r.punch_time)
                        AND p.TRNT_TYPE = IF(r.direction = 'IN', 1, 2)
                        AND (p.TASTATUS IS NULL OR p.TASTATUS <> 'D')
                  )
                  AND NOT EXISTS (
                      SELECT 1 FROM ta_time_attend_entry e
                      WHERE e.EMPSEQ = r.employee_id AND e.TRNT_DT = r.punch_date
                        AND e.TRNT_TIME = TIMESTAMP(r.punch_date, r.punch_time)
                        AND e.TRNT_TYPE = IF(r.direction = 'IN', '1', '2') AND e.STATUS = 'A'
                  )
                """, filters, rs -> {
            add(punches, key(rs), new Punch(rs.getObject(3, LocalDateTime.class), rs.getInt(4), rs.getString(5)));
        });

        Map<EmployeeDay, List<Interval>> adjustments = new HashMap<>();
        jdbc.query("""
                SELECT EMPSEQ, TRNT_DT, COALESCE(WORK_START_TIME, TRNT_TIME),
                       COALESCE(WORK_END_TIME, TRNT_TIME_TO)
                FROM ta_time_attend_entry WHERE EMPSEQ IN (:ids) AND TRNT_DT BETWEEN :from AND :to
                  AND STATUS = 'A' AND TRNT_TYPE IN ('P', 'O', 'C')
                """, filters, rs -> {
            LocalDateTime begin = rs.getObject(3, LocalDateTime.class);
            LocalDateTime finish = rs.getObject(4, LocalDateTime.class);
            if (begin != null && finish != null && finish.isAfter(begin)) {
                add(adjustments, key(rs), new Interval(begin, finish));
            }
        });

        Map<Integer, List<Leave>> leaves = new HashMap<>();
        jdbc.query("""
                SELECT a.EMPSEQ, a.FROM_DATE, a.TO_DATE, a.RESUMPTION_DATE, a.RESUMPTION_STATUS,
                       t.LEAVE_CODE, a.IS_HALF_DAY
                FROM ta_leave_apply a JOIN ta_leave_type t ON t.LEAVE_TYPE_ID = a.LEAVE_TYPE_ID
                WHERE a.EMPSEQ IN (:ids) AND a.STATUS = 'A' AND a.APPROVAL_STATUS IN ('APPROVED', 'RESUMED')
                  AND a.FROM_DATE <= :to AND
                      (a.TO_DATE >= :from OR (a.RESUMPTION_STATUS = 'APPROVED' AND a.RESUMPTION_DATE > :from))
                ORDER BY a.FROM_DATE, a.LEAVE_APP_ID
                """, filters, rs -> {
            LocalDate until = date(rs, 3);
            LocalDate resume = date(rs, 4);
            if (resume != null && !resume.equals(until) && "APPROVED".equals(rs.getString(5))) {
                until = resume.minusDays(1);
            }
            add(leaves, rs.getInt(1), new Leave(date(rs, 2), until, rs.getString(6), "Y".equals(rs.getString(7))));
        });

        Map<EmployeeDay, List<ApprovedCorrection>> corrections = new HashMap<>();
        jdbc.query("""
                SELECT r.employee_id, r.punch_date, r.direction, r.punch_time
                FROM ta_punch_correction_request r LEFT JOIN ta_time_attend_entry a ON a.DOCNO = r.adjustment_doc_no
                WHERE r.request_status = 'APPROVED' AND (r.adjustment_doc_no IS NULL OR a.STATUS = 'A')
                  AND r.employee_id IN (:ids) AND r.punch_date BETWEEN :from AND :to
                ORDER BY r.punch_time, r.request_id
                """, filters, rs -> {
            add(corrections, key(rs), new ApprovedCorrection(rs.getString(3), CLOCK.format(time(rs, 4))));
        });
        Map<LocalDate, String> holidayNames = holidays.namesBetween(from, to);
        Map<EmployeeDay, AttendanceOutageService.Outage> outageDays = new HashMap<>();
        for (var outage : outages.forReport(from, to, employeeIds)) {
            outageDays.put(new EmployeeDay(outage.employeeId(), outage.date()), outage);
        }
        List<EmployeeReport> results = new ArrayList<>();
        for (Employee employee : employees) {
            List<Day> rows = new ArrayList<>();
            for (LocalDate day = from; !day.isAfter(to); day = day.plusDays(1)) {
                if ((employee.joined() != null && day.isBefore(employee.joined()))
                        || (employee.terminated() != null && day.isAfter(employee.terminated()))) continue;
                EmployeeDay key = new EmployeeDay(employee.id(), day);
                Shift shift = shiftOn(shifts.getOrDefault(employee.id(), List.of()), day);
                Leave leave = leaveOn(leaves.getOrDefault(employee.id(), List.of()), day);
                var outage = outageDays.getOrDefault(key, outageDays.get(new EmployeeDay(null, day)));
                Day row = calculate(day, now, shift, leave, holidayNames.get(day), punches.getOrDefault(key, List.of()),
                        adjustments.getOrDefault(key, List.of()), outage, corrections.getOrDefault(key, List.of()));
                if (type == Type.DETAIL || row.shortage() > 0 || outage != null || !row.approvedCorrections().isEmpty()) rows.add(row);
            }
            if (!rows.isEmpty()) results.add(new EmployeeReport(employee, rows, sum(rows)));
        }
        return new Report(type, from, to, results, sum(results.stream().flatMap(e -> e.days().stream()).toList()));
    }

    private static Shift shiftOn(List<Shift> shifts, LocalDate day) {
        return shifts.stream().filter(s -> s.effective() == null || !s.effective().isAfter(day)).findFirst().orElse(null);
    }

    private static Leave leaveOn(List<Leave> leaves, LocalDate day) {
        return leaves.stream().filter(l -> !day.isBefore(l.from()) && !day.isAfter(l.to())).findFirst().orElse(null);
    }

    private static Day calculate(LocalDate date, LocalDateTime now, Shift shift, Leave leave, String holidayName,
                                 List<Punch> punches, List<Interval> adjustments, AttendanceOutageService.Outage outage,
                                 List<ApprovedCorrection> corrections) {
        Interval morning = shift == null ? null : interval(date, shift.start(), shift.end());
        Interval afternoon = shift == null ? null : interval(date, shift.secondStart(), shift.secondEnd());
        LocalDateTime splitAt = afternoon == null ? null : afternoon.from();
        PunchPair first = pair(punches, splitAt, false);
        PunchPair second = splitAt == null ? new PunchPair(null, null) : pair(punches, splitAt, true);
        List<Interval> worked = new ArrayList<>();
        if (first.interval() != null) worked.add(first.interval());
        if (second.interval() != null) worked.add(second.interval());
        int attended = mergedMinutes(worked);
        List<Interval> credited = new ArrayList<>(worked);
        credited.addAll(adjustments);
        int authorized = mergedMinutes(credited) - attended;

        boolean holiday = holidayName != null || date.getDayOfWeek() == DayOfWeek.FRIDAY;
        boolean rest = date.getDayOfWeek() == DayOfWeek.SATURDAY;
        int scheduled = holiday || rest ? 0 : minutes(morning) + minutes(afternoon);
        if (leave != null) authorized += leave.halfDay() ? scheduled / 2 : scheduled;
        Interval finalShift = afternoon == null ? morning : afternoon;
        boolean stillScheduled = date.isAfter(now.toLocalDate()) || (finalShift != null && finalShift.to().isAfter(now));
        int shortage = stillScheduled || outage != null ? 0 : Math.max(0, scheduled - attended - authorized);
        int late = scheduled == 0 || shift == null || leave != null ? 0
                : lateMinutes(morning, first.in(), shift.grace()) + lateMinutes(afternoon, second.in(), shift.grace());
        String status = outage != null ? "Attendance outage" : status(stillScheduled, holiday, holidayName, rest, leave, morning, afternoon,
                first.incomplete() || second.incomplete(), punches.isEmpty(), attended, authorized, shortage);
        Punch lastOut = second.out() == null ? first.out() : second.out();
        Punch firstIn = first.in() == null ? second.in() : first.in();
        return new Day(date, shiftLabel(morning, afternoon), clock(firstIn), clock(lastOut), clock(first.out()), clock(second.in()),
                clock(second.out()), firstIn == null ? null : firstIn.location(), lastOut == null ? null : lastOut.location(),
                scheduled, attended, late, authorized, shortage, status,
                outage == null ? null : outage.cause().label(), outage == null ? null : outage.remarks(), List.copyOf(corrections));
    }

    private static String status(boolean stillScheduled, boolean holiday, String holidayName, boolean rest, Leave leave,
                                 Interval morning, Interval afternoon, boolean incomplete, boolean noPunch,
                                 int attended, int authorized, int shortage) {
        if (holiday) return holidayName == null ? "Weekly holiday" : "Holiday: " + holidayName;
        if (rest) return "Rest day";
        if (stillScheduled) return "Scheduled";
        if (leave != null) return (leave.halfDay() ? "Half-day leave · " : "Leave · ") + leave.code();
        if (morning == null && afternoon == null) return "No shift";
        if (incomplete) return "Missing punch";
        if (noPunch && attended == 0 && authorized == 0) return "Absent";
        return shortage > 0 ? "Shortage" : "Complete";
    }

    private static PunchPair pair(List<Punch> punches, LocalDateTime split, boolean second) {
        Comparator<Punch> byTime = Comparator.comparing(Punch::time);
        Punch in = punches.stream().filter(p -> p.type() == 1 && (split == null || second == !p.time().isBefore(split)))
                .min(byTime).orElse(null);
        Punch out = punches.stream().filter(p -> p.type() == 2 && (split == null || second == p.time().isAfter(split)))
                .max(byTime).orElse(null);
        return new PunchPair(in, out);
    }

    private static Interval interval(LocalDate date, LocalTime start, LocalTime end) {
        if (start == null || end == null || start.equals(end)) return null;
        return new Interval(date.atTime(start), (end.isBefore(start) ? date.plusDays(1) : date).atTime(end));
    }

    private static int lateMinutes(Interval shift, Punch in, int grace) {
        if (shift == null || in == null) return 0;
        long delay = ChronoUnit.MINUTES.between(shift.from(), in.time());
        return delay > Math.max(0, grace) ? (int) delay : 0;
    }

    private static int mergedMinutes(List<Interval> intervals) {
        int total = 0;
        Interval current = null;
        for (Interval interval : intervals.stream().sorted(Comparator.comparing(Interval::from)).toList()) {
            if (current == null || interval.from().isAfter(current.to())) {
                total += minutes(current);
                current = interval;
            } else if (interval.to().isAfter(current.to())) {
                current = new Interval(current.from(), interval.to());
            }
        }
        return total + minutes(current);
    }

    public static String hours(int minutes) {
        return String.format(Locale.ROOT, "%d:%02d", minutes / 60, minutes % 60);
    }

    private static int minutes(Interval interval) {
        return interval == null ? 0 : (int) ChronoUnit.MINUTES.between(interval.from(), interval.to());
    }

    private static String shiftLabel(Interval morning, Interval afternoon) {
        return String.join(" / ", java.util.stream.Stream.of(morning, afternoon).filter(Objects::nonNull)
                .map(i -> CLOCK.format(i.from()) + "–" + CLOCK.format(i.to())).toList());
    }

    private static String clock(Punch punch) { return punch == null ? "" : CLOCK.format(punch.time()); }

    private static Totals sum(List<Day> rows) {
        int scheduled = 0, attended = 0, late = 0, authorized = 0, shortage = 0;
        for (Day row : rows) {
            scheduled += row.scheduled();
            attended += row.attended();
            late += row.late();
            authorized += row.authorized();
            shortage += row.shortage();
        }
        return new Totals(scheduled, attended, late, authorized, shortage);
    }

    private static EmployeeDay key(ResultSet rs) throws SQLException { return new EmployeeDay(rs.getInt(1), date(rs, 2)); }
    private static LocalDate date(ResultSet rs, int column) throws SQLException { return rs.getObject(column, LocalDate.class); }
    private static LocalTime time(ResultSet rs, int column) throws SQLException { return rs.getObject(column, LocalTime.class); }
    private static LocalDate asDay(Date date) {
        return date instanceof java.sql.Date sqlDate ? sqlDate.toLocalDate() : date.toInstant().atZone(KUWAIT).toLocalDate();
    }

    private static <K,V> void add(Map<K,List<V>> map, K key, V value) {
        map.computeIfAbsent(key, ignored -> new ArrayList<>()).add(value);
    }
}
