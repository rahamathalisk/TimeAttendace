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
                           String jobTitle, String grade, LocalDate joined, LocalDate terminated, Integer departmentId) {}
    public record Day(LocalDate date, String shift, String inTime, String outTime, String firstOut, String secondIn,
                      String secondOut, String inLocation, String outLocation, int scheduled, int attended,
                      int late, int authorized, int shortage, int graceWaived, String status, String outageCause, String remarks,
                      List<ApprovedCorrection> approvedCorrections,
                      @com.fasterxml.jackson.annotation.JsonIgnore List<String> exceptions) {}
    public record ApprovedCorrection(String direction, String time) {}
    public record Totals(int scheduled, int attended, int late, int authorized, int shortage) {}
    public record EmployeeReport(Employee employee, List<Day> days, Totals totals) {}
    public record Report(Type type, LocalDate from, LocalDate to, List<EmployeeReport> employees, Totals totals) {}

    private record EmployeeDay(Integer employeeId, LocalDate date) {}
    record Punch(LocalDateTime time, int type, String location) {}
    record Interval(LocalDateTime from, LocalDateTime to) {}
    record Shift(LocalDate effective, LocalTime start, LocalTime end,
                         LocalTime secondStart, LocalTime secondEnd, int grace, int graceOut) {
        Interval first(LocalDate date) { return interval(date, start, end); }
        Interval second(LocalDate date) {
            if (start != null && secondStart != null && secondStart.isBefore(start)) date = date.plusDays(1);
            return interval(date, secondStart, secondEnd);
        }
    }
    record Leave(LocalDate from, LocalDate to, String code, boolean halfDay) {}
    private record Work(Punch firstIn, Punch lastOut, List<Interval> intervals, boolean incomplete) {}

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
                       COALESCE(p.LNG_DESC, e.DesigCode) AS JobTitle, e.JrsrInd, e.Doj, e.TerminateDate, e.DeptCode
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
                date(rs, 8), date(rs, 9), rs.getObject(10, Integer.class)));
        if (employees.isEmpty()) return new Report(type, from, to, List.of(), sum(List.of()));
        List<Integer> employeeIds = employees.stream().map(Employee::id).toList();
        filters.addValue("ids", employeeIds).addValue("punchEnd", to.plusDays(1));

        Map<Integer, List<Shift>> shifts = new HashMap<>();
        jdbc.query("""
                SELECT EMPSEQ, EffectiveFrom, TIME(shift1from), TIME(shift1To), TIME(shift2from),
                       TIME(shift2To), graceInTime, GraceOutTime, 1 AS current_shift, ShiftId, ShiftId AS revision_id
                FROM ta_shift WHERE EMPSEQ IN (:ids) AND (EffectiveFrom IS NULL OR EffectiveFrom <= :punchEnd)
                UNION ALL
                SELECT EMPSEQ, EffectiveFrom, TIME(shift1from), TIME(shift1To), TIME(shift2from),
                       TIME(shift2To), graceInTime, GraceOutTime, 0, ShiftId, LogID
                FROM ta_shift_log l WHERE EMPSEQ IN (:ids) AND (EffectiveFrom IS NULL OR EffectiveFrom <= :punchEnd)
                  AND NOT EXISTS (SELECT 1 FROM ta_shift_log removed
                    WHERE removed.ShiftId=l.ShiftId AND removed.EMPSEQ=l.EMPSEQ
                    AND removed.Creprogid='SHIFT_REMOVED' AND l.EffectiveFrom > removed.EffectiveFrom
                    AND removed.LogID > l.LogID)
                ORDER BY EffectiveFrom DESC, current_shift DESC, ShiftId DESC, revision_id DESC
                """, filters, rs -> {
            add(shifts, rs.getInt(1), new Shift(date(rs, 2), time(rs, 3), time(rs, 4),
                    time(rs, 5), time(rs, 6), rs.getInt(7), rs.getInt(8)));
        });

        Map<EmployeeDay, List<Punch>> punches = new HashMap<>();
        jdbc.query("""
                SELECT p.EMPSEQ, p.TRNT_DT, p.TRNT_TIME, p.TRNT_TYPE,
                       COALESCE(NULLIF(p.LOCATION_NAME, ''), NULLIF(p.GEO_LOCATION, ''), l.LocDesc, p.GEO_LOC_ADD)
                FROM ta_time_attend_data p LEFT JOIN ta_location l ON l.LocCode = p.LOCATION
                WHERE p.EMPSEQ IN (:ids) AND p.TRNT_DT BETWEEN :from AND :punchEnd
                  AND p.TRNT_TYPE IN (1, 2) AND (p.TASTATUS IS NULL OR p.TASTATUS <> 'D')
                UNION ALL
                SELECT e.EMPSEQ, e.TRNT_DT, e.TRNT_TIME, CAST(e.TRNT_TYPE AS UNSIGNED), e.WORK_LOCATION
                FROM ta_time_attend_entry e WHERE e.EMPSEQ IN (:ids)
                  AND e.TRNT_DT BETWEEN :from AND :punchEnd AND e.STATUS = 'A'
                  AND e.TRNT_TYPE IN ('1', '2') AND e.TRNT_TIME IS NOT NULL
                UNION ALL
                SELECT r.employee_id, r.punch_date, TIMESTAMP(r.punch_date, r.punch_time),
                       IF(r.direction = 'IN', 1, 2), NULL
                FROM ta_punch_correction_request r
                WHERE r.request_status = 'APPROVED' AND r.reversed_at_utc IS NULL AND r.adjustment_doc_no IS NULL
                  AND r.employee_id IN (:ids) AND r.punch_date BETWEEN :from AND :punchEnd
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
            LocalTime clock = time(rs, 3);
            if (clock == null) return;
            var stamp = date(rs, 2).atTime(clock);
            add(punches, workDay(shifts, rs.getInt(1), stamp), new Punch(stamp, rs.getInt(4), rs.getString(5)));
        });

        Map<EmployeeDay, List<Interval>> adjustments = new HashMap<>();
        jdbc.query("""
                SELECT EMPSEQ, TRNT_DT, COALESCE(WORK_START_TIME, TRNT_TIME),
                       COALESCE(WORK_END_TIME, TRNT_TIME_TO)
                FROM ta_time_attend_entry WHERE EMPSEQ IN (:ids) AND TRNT_DT BETWEEN :from AND :punchEnd
                  AND STATUS = 'A' AND TRNT_TYPE IN ('P', 'O', 'C')
                """, filters, rs -> {
            LocalDateTime begin = rs.getObject(3, LocalDateTime.class);
            LocalDateTime finish = rs.getObject(4, LocalDateTime.class);
            if (begin != null && finish != null && finish.isAfter(begin)) {
                add(adjustments, workDay(shifts, rs.getInt(1), begin), new Interval(begin, finish));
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
            boolean halfDay = "Y".equals(rs.getString(7));
            if (resume != null && "APPROVED".equals(rs.getString(5))) {
                until = LeaveService.leaveThroughDate(until, resume, halfDay);
            }
            add(leaves, rs.getInt(1), new Leave(date(rs, 2), until, rs.getString(6), halfDay));
        });

        Map<EmployeeDay, List<ApprovedCorrection>> corrections = new HashMap<>();
        jdbc.query("""
                SELECT r.employee_id, r.punch_date, r.direction, r.punch_time
                FROM ta_punch_correction_request r LEFT JOIN ta_time_attend_entry a
                  ON a.DOCNO = r.adjustment_doc_no AND a.EMPSEQ = r.employee_id
                WHERE r.request_status = 'APPROVED' AND r.reversed_at_utc IS NULL
                  AND (r.adjustment_doc_no IS NULL OR a.STATUS = 'A')
                  AND r.employee_id IN (:ids) AND r.punch_date BETWEEN :from AND :punchEnd
                ORDER BY r.punch_time, r.request_id
                """, filters, rs -> {
            var stamp = date(rs, 2).atTime(time(rs, 4));
            add(corrections, workDay(shifts, rs.getInt(1), stamp), new ApprovedCorrection(rs.getString(3), CLOCK.format(stamp)));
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
                if (type == Type.DETAIL || inShortageReport(row)) rows.add(row);
            }
            if (!rows.isEmpty()) results.add(new EmployeeReport(employee, rows, sum(rows)));
        }
        return new Report(type, from, to, results, sum(results.stream().flatMap(e -> e.days().stream()).toList()));
    }

    private static boolean inShortageReport(Day day) {
        return day.shortage() > 0 || day.outageCause() != null || !day.approvedCorrections().isEmpty();
    }

    // The combined PDF includes the full period, but only for employees in the screen results.
    public static Report forExport(Report report, Type screen, List<Integer> expectedIds) {
        var groups = report.employees();
        if (screen == Type.SHORTAGE && report.type() == Type.DETAIL) {
            groups = groups.stream().filter(group -> group.days().stream()
                    .anyMatch(LiveAttendanceReport::inShortageReport)).toList();
        }
        if (expectedIds != null) {
            var ids = new java.util.HashSet<>(expectedIds);
            if (ids.isEmpty() || ids.size() != expectedIds.size() || groups.size() != ids.size()
                    || groups.stream().anyMatch(group -> !ids.contains(group.employee().id()))) {
                throw new IllegalStateException("The employee list changed. Refresh the report before downloading.");
            }
        }
        return groups == report.employees() ? report : new Report(report.type(), report.from(), report.to(), groups,
                sum(groups.stream().flatMap(group -> group.days().stream()).toList()));
    }

    private static Shift shiftOn(List<Shift> shifts, LocalDate day) {
        return shifts.stream().filter(s -> s.effective() == null || !s.effective().isAfter(day)).findFirst().orElse(null);
    }

    private static Leave leaveOn(List<Leave> leaves, LocalDate day) {
        return leaves.stream().filter(l -> !day.isBefore(l.from()) && !day.isAfter(l.to())).findFirst().orElse(null);
    }

    static Day calculate(LocalDate date, LocalDateTime now, Shift shift, Leave leave, String holidayName,
                                 List<Punch> punches, List<Interval> adjustments, AttendanceOutageService.Outage outage,
                                 List<ApprovedCorrection> corrections) {
        Interval morning = shift == null ? null : shift.first(date);
        Interval afternoon = shift == null ? null : shift.second(date);
        var ordered = orderedPunches(punches);
        int boundary = splitIndex(ordered, morning, afternoon);
        Work first = work(ordered.subList(0, boundary));
        Work second = work(ordered.subList(boundary, ordered.size()));
        List<Interval> credited = new ArrayList<>(first.intervals());
        credited.addAll(second.intervals());
        int attended = mergedMinutes(credited);
        // Approved permission and outside duty may offset shortage even outside scheduled hours.
        credited.addAll(adjustments);
        int authorized = mergedMinutes(credited) - attended;
        if (shift != null) {
            applyGrace(credited, morning, first, shift.graceOut());
            applyGrace(credited, afternoon, second, shift.graceOut());
        }
        int waived = mergedMinutes(credited) - attended - authorized;

        boolean holiday = holidayName != null || date.getDayOfWeek() == DayOfWeek.FRIDAY;
        boolean rest = date.getDayOfWeek() == DayOfWeek.SATURDAY;
        int scheduled = holiday || rest ? 0 : minutes(morning) + minutes(afternoon);
        if (leave != null) authorized += leave.halfDay() ? scheduled / 2 : scheduled;
        Interval finalShift = afternoon == null ? morning : afternoon;
        boolean stillScheduled = date.isAfter(now.toLocalDate()) || (finalShift != null && finalShift.to().isAfter(now));
        int deficit = stillScheduled || outage != null ? 0 : Math.max(0, scheduled - attended - authorized);
        int graceWaived = Math.min(deficit, waived);
        int shortage = deficit - graceWaived;
        int late = scheduled == 0 || shift == null || leave != null ? 0
                : lateMinutes(morning, first.firstIn(), shift.grace()) + lateMinutes(afternoon, second.firstIn(), shift.grace());
        String status = outage != null ? "Attendance outage" : status(stillScheduled, holiday, holidayName, rest, leave, morning, afternoon,
                first.incomplete() || second.incomplete(), punches.isEmpty(), attended, authorized, shortage);
        Punch lastOut = second.lastOut() == null ? first.lastOut() : second.lastOut();
        Punch firstIn = first.firstIn() == null ? second.firstIn() : first.firstIn();
        String firstOut = clock(first.lastOut());
        String secondIn = clock(second.firstIn());
        String secondOut = clock(second.lastOut());
        if (afternoon == null && first.intervals().size() > 1) {
            firstOut = CLOCK.format(first.intervals().get(0).to());
            secondIn = CLOCK.format(first.intervals().get(1).from());
            secondOut = clock(lastOut);
        }
        List<String> exceptions = new ArrayList<>();
        if (outage == null && !stillScheduled) {
            if (first.incomplete() || second.incomplete()) exceptions.add("Missing punch");
            if ("No shift".equals(status)) exceptions.add("No shift");
            if ("Absent".equals(status)) exceptions.add("Absent");
            if (shortage > 0) exceptions.add("Shortage");
            if (attended > 0 && (scheduled == 0 || attended >= scheduled + 120)) exceptions.add("Unusual hours");
        }
        if (leave != null && !leave.halfDay() && !punches.isEmpty()) exceptions.add("Punch during leave");
        return new Day(date, shiftLabel(morning, afternoon), clock(firstIn), clock(lastOut), firstOut, secondIn,
                secondOut, firstIn == null ? null : firstIn.location(), lastOut == null ? null : lastOut.location(),
                scheduled, attended, late, authorized, shortage, graceWaived, status,
                outage == null ? null : outage.cause().label(), outage == null ? null : outage.remarks(), List.copyOf(corrections), List.copyOf(exceptions));
    }

    private static String status(boolean stillScheduled, boolean holiday, String holidayName, boolean rest, Leave leave,
                                 Interval morning, Interval afternoon, boolean incomplete, boolean noPunch,
                                 int attended, int authorized, int shortage) {
        if (holiday) return holidayName == null ? "Weekly holiday" : "Holiday: " + holidayName;
        if (rest) return "Rest day";
        if (leave != null) return (leave.halfDay() ? "Half-day leave · " : "Leave · ") + leave.code();
        if (stillScheduled) return "Scheduled";
        if (morning == null && afternoon == null) return "No shift";
        if (incomplete) return "Missing punch";
        if (noPunch && attended == 0 && authorized == 0) return "Absent";
        return shortage > 0 ? "Shortage" : "Complete";
    }

    // Each punch belongs to exactly one shift date, even on the first/last day of an enquiry.
    private static EmployeeDay workDay(Map<Integer, List<Shift>> shifts, int id, LocalDateTime time) {
        LocalDate date = time.toLocalDate();
        List<Shift> history = shifts.getOrDefault(id, List.of());
        return new EmployeeDay(id, shiftDate(date, time, shiftOn(history, date.minusDays(1)), shiftOn(history, date)));
    }

    static LocalDate shiftDate(LocalDate date, LocalDateTime time, Shift previous, Shift current) {
        if (previous == null) return date;
        LocalDate yesterday = date.minusDays(1);
        Interval last = previous.second(yesterday);
        if (last == null) last = previous.first(yesterday);
        if (last == null || !last.to().toLocalDate().equals(date)) return date;
        LocalTime next = current != null && current.start() != null ? current.start() : previous.start();
        LocalDateTime boundary = date.atTime(next);
        if (boundary.isAfter(last.to())) boundary = midpoint(last.to(), boundary);
        return !time.isAfter(last.to()) || time.isBefore(boundary) ? yesterday : date;
    }

    private static LocalDateTime midpoint(LocalDateTime from, LocalDateTime to) {
        return from.plusSeconds(ChronoUnit.SECONDS.between(from, to) / 2);
    }

    private static List<Punch> orderedPunches(List<Punch> punches) {
        if (punches.size() < 2) return punches;
        // Manual adjustments can also be mirrored in the legacy punch table.
        var ordered = new ArrayList<Punch>(punches.size());
        for (Punch punch : punches.stream().sorted(Comparator.comparing(Punch::time)
                .thenComparing(Comparator.comparingInt(Punch::type).reversed())).toList()) {
            if (!ordered.isEmpty() && ordered.getLast().type() == punch.type()
                    && ordered.getLast().time().equals(punch.time())) continue;
            ordered.add(punch);
        }
        return ordered;
    }

    private static int splitIndex(List<Punch> punches, Interval morning, Interval afternoon) {
        if (morning == null || afternoon == null) return punches.size();
        var split = midpoint(morning.to(), afternoon.from());
        for (int i = 0; i < punches.size(); i++) {
            Punch punch = punches.get(i);
            if (punch.time().isBefore(split) || (punch.time().equals(split) && punch.type() == 2)) continue;
            // Keep an IN/OUT pair together when one end falls inside the gap. A pair spanning
            // both shifts without either middle punch remains flagged for manual review.
            if (i > 0 && punches.get(i - 1).type() == 1 && punch.type() == 2) {
                if (!punches.get(i - 1).time().isBefore(morning.to())) return i - 1;
                if (!punch.time().isAfter(afternoon.from())) return i + 1;
            }
            return i;
        }
        return punches.size();
    }

    private static Work work(List<Punch> punches) {
        List<Interval> intervals = new ArrayList<>();
        Punch first = null, last = null, open = null;
        boolean incomplete = false;
        for (Punch punch : punches) {
            if (punch.type() == 1) {
                if (first == null) first = punch;
                if (open != null) incomplete = true;
                open = punch;
            } else {
                last = punch;
                if (open != null && punch.time().isAfter(open.time())) {
                    intervals.add(new Interval(open.time(), punch.time()));
                } else incomplete = true;
                open = null;
            }
        }
        return new Work(first, last, intervals, incomplete || open != null);
    }

    private static void applyGrace(List<Interval> credited, Interval shift, Work work, int grace) {
        if (grace <= 0 || shift == null || work.incomplete() || work.intervals().isEmpty()) return;
        LocalDateTime out = work.lastOut().time();
        if (out.isAfter(shift.from()) && out.isBefore(shift.to()) && !out.isBefore(shift.to().minusMinutes(grace))) {
            credited.add(new Interval(out, shift.to()));
        }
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

    private static LocalDate date(ResultSet rs, int column) throws SQLException { return rs.getObject(column, LocalDate.class); }
    private static LocalTime time(ResultSet rs, int column) throws SQLException { return rs.getObject(column, LocalTime.class); }
    private static LocalDate asDay(Date date) {
        return date instanceof java.sql.Date sqlDate ? sqlDate.toLocalDate() : date.toInstant().atZone(KUWAIT).toLocalDate();
    }

    private static <K,V> void add(Map<K,List<V>> map, K key, V value) {
        map.computeIfAbsent(key, ignored -> new ArrayList<>()).add(value);
    }
}
