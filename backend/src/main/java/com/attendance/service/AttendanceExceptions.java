package com.attendance.service;

import com.attendance.security.UserPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;

@Service
public class AttendanceExceptions {
    private final LiveAttendanceReport reports;
    private final PunchCorrectionService corrections;

    public AttendanceExceptions(LiveAttendanceReport reports, PunchCorrectionService corrections) {
        this.reports = reports;
        this.corrections = corrections;
    }

    public record Entry(String number, String name, LocalDate date, String shift, String inTime,
                        String outTime, Integer attended, Integer shortage, List<String> issues, List<Long> requests) {}
    private record Key(int employee, LocalDate date) {}

    @Transactional(readOnly = true)
    public List<Entry> list(UserPrincipal reviewer, Date from, Date to) {
        var report = reports.generate(LiveAttendanceReport.Type.DETAIL, null,
                corrections.reviewerDepartment(reviewer), null, null, from, to);
        return merge(report, corrections.queue(reviewer));
    }

    static List<Entry> merge(LiveAttendanceReport.Report report, List<PunchCorrectionService.Request> requests) {
        Map<Key, List<PunchCorrectionService.Request>> pending = new HashMap<>();
        for (var request : requests) {
            if (!request.date().isBefore(report.from()) && !request.date().isAfter(report.to())) {
                pending.computeIfAbsent(new Key(request.employeeId(), request.date()), k -> new ArrayList<>()).add(request);
            }
        }
        var rows = new ArrayList<Entry>();
        for (var group : report.employees()) {
            var employee = group.employee();
            for (var day : group.days()) {
                var queue = pending.remove(new Key(employee.id(), day.date()));
                if (day.exceptions().isEmpty() && queue == null) continue;
                var issues = new ArrayList<>(day.exceptions());
                if (queue != null) issues.add("Pending correction");
                rows.add(new Entry(employee.number(), employee.name(), day.date(), day.shift(), day.inTime(),
                        day.outTime(), day.attended(), day.shortage(), issues, ids(queue)));
            }
        }
        // A correction can still be pending for an employee outside the current report roster.
        for (var queue : pending.values()) {
            var request = queue.getFirst();
            rows.add(new Entry(request.employeeNumber(), request.employeeName(), request.date(), null,
                    null, null, null, null, List.of("Pending correction"), ids(queue)));
        }
        rows.sort(Comparator.comparing(Entry::date).reversed().thenComparing(Entry::number));
        return rows;
    }

    private static List<Long> ids(List<PunchCorrectionService.Request> requests) {
        return requests == null ? List.of() : requests.stream().map(PunchCorrectionService.Request::id).toList();
    }
}
