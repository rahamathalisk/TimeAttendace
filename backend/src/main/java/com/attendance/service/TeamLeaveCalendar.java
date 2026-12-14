package com.attendance.service;

import com.attendance.repository.TALeaveApplyRepository;
import com.attendance.security.UserPrincipal;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.util.*;

@Service
public class TeamLeaveCalendar {
    private final JdbcTemplate jdbc;
    private final HolidayService holidays;
    private final TALeaveApplyRepository requests;
    private final LeaveWorkflowService workflow;
    private final ManualAudit audit;

    public TeamLeaveCalendar(JdbcTemplate jdbc, HolidayService holidays, TALeaveApplyRepository requests,
                             LeaveWorkflowService workflow, ManualAudit audit) {
        this.jdbc = jdbc;
        this.holidays = holidays;
        this.requests = requests;
        this.workflow = workflow;
        this.audit = audit;
    }

    public record Calendar(int department, String name, int minimum, List<Day> days) {}
    public record Day(LocalDate date, String holiday, boolean working, int teamSize, int available,
                      boolean overlap, boolean belowMinimum, List<Away> away) {}
    public record Away(String name, String period) {}
    public record Impact(int minimum, int overlaps, List<LocalDate> shortages, Integer lowest) {}
    record Person(int id, String name, LocalDate joined, LocalDate ended) {}
    record Absence(int employee, LocalDate from, LocalDate to, String period) {}
    private record Department(int id, String name, int minimum) {}

    @Transactional(readOnly = true)
    public Calendar month(UserPrincipal user, Integer department, YearMonth month) {
        if (!user.isAdminRole() || department == null) {
            var own = jdbc.queryForList("""
                    SELECT DeptCode FROM ta_employee WHERE EmpNo=? AND Status='A' AND DeptCode IS NOT NULL
                    """, Integer.class, user.getEmpNo()).stream().findFirst();
            if (own.isEmpty() || department != null && !department.equals(own.get())) {
                throw new AccessDeniedException("Choose your own department.");
            }
            department = own.get();
        }
        return calendar(department, month.atDay(1), month.atEndOfMonth(), null);
    }

    @Transactional(readOnly = true)
    public Impact impact(UserPrincipal user, int id) {
        if (user.isEmployeeScoped()) throw new AccessDeniedException("Approval access required.");
        var app = requests.findById(id).filter(a -> "PENDING".equals(a.getApprovalStatus()) && "A".equals(a.getStatus()))
                .orElseThrow(() -> new IllegalArgumentException("This request is no longer in your queue."));
        if (workflow.assignedTo(List.of(app), LeaveWorkflowService.Type.LEAVE, user).isEmpty()) {
            throw new AccessDeniedException("This request is not assigned to you.");
        }
        Integer dept = jdbc.queryForObject("SELECT DeptCode FROM ta_employee WHERE EmpSeq=?", Integer.class, app.getEmpSeq());
        if (dept == null) throw new IllegalArgumentException("No department is assigned.");
        LocalDate from = HolidayService.calendarDate(app.getFromDate());
        LocalDate to = HolidayService.calendarDate(app.getToDate());
        var proposed = new Absence(app.getEmpSeq(), from, to, "Y".equals(app.getIsHalfDay()) ? app.getHalfDayPeriod() : null);
        Calendar result = calendar(dept, from, to, proposed);
        var work = result.days().stream().filter(Day::working).toList();
        return new Impact(result.minimum(), (int) work.stream().filter(Day::overlap).count(),
                work.stream().filter(Day::belowMinimum).map(Day::date).toList(),
                work.stream().map(Day::available).min(Integer::compareTo).orElse(null));
    }

    @Transactional
    public void minimum(int department, int minimum, int expected) {
        if (minimum < 0 || minimum > 9999) throw new IllegalArgumentException("Enter a minimum between 0 and 9999.");
        jdbc.update("""
                INSERT INTO ta_leave_staffing (dept_code, minimum_staff)
                SELECT DeptCode, 1 FROM ta_department WHERE DeptCode=? AND Status='A'
                ON DUPLICATE KEY UPDATE minimum_staff=minimum_staff
                """, department);
        int before = department(department).minimum();
        if (before != expected) throw new IllegalArgumentException("The staffing minimum changed. Refresh and try again.");
        if (before == minimum) return;
        jdbc.update("UPDATE ta_leave_staffing SET minimum_staff=? WHERE dept_code=?", minimum, department);
        audit.record("LEAVE_STAFFING", Integer.toString(department), "UPDATE",
                Map.of("minimumStaff", before), Map.of("minimumStaff", minimum), "Department staffing minimum");
    }

    private Department department(int id) {
        return jdbc.query("""
                SELECT d.DeptCode, d.DeptName, COALESCE(s.minimum_staff,1)
                FROM ta_department d LEFT JOIN ta_leave_staffing s ON s.dept_code=d.DeptCode
                WHERE d.DeptCode=? AND d.Status='A'
                """, (r, n) -> new Department(r.getInt(1), r.getString(2), r.getInt(3)), id)
                .stream().findFirst().orElseThrow(() -> new IllegalArgumentException("Choose an active department."));
    }

    private Calendar calendar(int department, LocalDate from, LocalDate to, Absence proposed) {
        var dept = department(department);
        var people = jdbc.query("""
                SELECT EmpSeq, EmpName, Doj, TerminateDate FROM ta_employee
                WHERE DeptCode=? AND (Status='A' OR TerminateDate IS NOT NULL)
                AND (Doj IS NULL OR Doj<=?) AND (TerminateDate IS NULL OR TerminateDate>=?) ORDER BY EmpName, EmpSeq
                """, (r, i) -> new Person(r.getInt(1), r.getString(2), r.getObject(3,LocalDate.class),
                    r.getObject(4,LocalDate.class)), department, to, from);
        var absences = jdbc.query("""
                SELECT a.EMPSEQ, a.FROM_DATE, a.TO_DATE, a.IS_HALF_DAY, a.HALF_DAY_PERIOD,
                       CASE WHEN a.RESUMPTION_STATUS='APPROVED' THEN a.RESUMPTION_DATE END AS resumed
                FROM ta_leave_apply a JOIN ta_employee e ON e.EmpSeq=a.EMPSEQ
                WHERE e.DeptCode=? AND a.STATUS='A' AND a.APPROVAL_STATUS IN ('APPROVED','RESUMED')
                  AND a.FROM_DATE<=? AND (a.TO_DATE>=? OR a.RESUMPTION_DATE>?)
                """, (r, i) -> {
            boolean half = "Y".equalsIgnoreCase(r.getString(4));
            var end = r.getObject(3, LocalDate.class);
            var resumed = r.getObject(6, LocalDate.class);
            return new Absence(r.getInt(1), r.getObject(2,LocalDate.class),
                    resumed == null ? end : LeaveService.leaveThroughDate(end, resumed, half), half ? r.getString(5) : null);
        }, department, to, from, from);
        if (proposed != null) absences.add(proposed);
        var closures = holidays.namesBetween(from, to);
        return new Calendar(department, dept.name(), dept.minimum(), from.datesUntil(to.plusDays(1))
                .map(day -> availability(day, closures.get(day), dept.minimum(), people, absences, proposed)).toList());
    }

    static Day availability(LocalDate date, String holiday, int minimum, List<Person> people,
                            List<Absence> absences, Absence proposed) {
        boolean working = holiday == null && date.getDayOfWeek() != DayOfWeek.FRIDAY && date.getDayOfWeek() != DayOfWeek.SATURDAY;
        // Union periods per person so duplicate or adjacent half days cannot double count a person.
        Map<Integer, Integer> absent = new HashMap<>();
        for (var a : absences) {
            if (!date.isBefore(a.from()) && !date.isAfter(a.to())) {
                int mask = "AM".equals(a.period()) ? 1 : "PM".equals(a.period()) ? 2 : 3;
                absent.merge(a.employee(), mask, (left, right) -> left | right);
            }
        }
        int size = 0, am = 0, pm = 0;
        List<Away> away = new ArrayList<>();
        for (var person : people) {
            if (person.joined() != null && person.joined().isAfter(date)
                    || person.ended() != null && person.ended().isBefore(date)) continue;
            size++;
            int mask = absent.getOrDefault(person.id(), 0);
            if ((mask & 1) != 0) am++;
            if ((mask & 2) != 0) pm++;
            if (mask != 0) away.add(new Away(person.name(), mask == 1 ? "AM" : mask == 2 ? "PM" : "Full day"));
        }
        int concurrent = proposed != null && "AM".equals(proposed.period()) ? am
                : proposed != null && "PM".equals(proposed.period()) ? pm : Math.max(am, pm);
        int available = size - concurrent;
        return new Day(date, holiday, working, size, available, concurrent > 1, working && available < minimum, away);
    }
}
