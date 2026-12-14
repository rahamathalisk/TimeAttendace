package com.attendance.controller;

import com.attendance.security.UserPrincipal;
import com.attendance.service.AccrualMonitor;
import com.attendance.service.EmployeeLeaveStatement;
import com.attendance.service.TeamLeaveCalendar;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.YearMonth;
import java.util.Map;

@RestController
@RequestMapping("/api/leave")
public class LeaveInsightsController {
    private final EmployeeLeaveStatement statements;
    private final TeamLeaveCalendar calendar;
    private final AccrualMonitor accrual;

    public LeaveInsightsController(EmployeeLeaveStatement statements, TeamLeaveCalendar calendar, AccrualMonitor accrual) {
        this.statements = statements;
        this.calendar = calendar;
        this.accrual = accrual;
    }

    @GetMapping("/statement")
    public EmployeeLeaveStatement.Statement statement(@RequestParam(required = false) String empNo,
            @RequestParam int year, @AuthenticationPrincipal UserPrincipal user) {
        return statements.forEmployee(user, empNo, year);
    }

    @GetMapping("/calendar")
    public TeamLeaveCalendar.Calendar calendar(@RequestParam(required = false) Integer department,
            @RequestParam String month, @AuthenticationPrincipal UserPrincipal user) {
        if (!month.matches("[1-9][0-9]{3}-(0[1-9]|1[0-2])")) throw new IllegalArgumentException("Choose a valid month.");
        return calendar.month(user, department, YearMonth.parse(month));
    }

    @GetMapping("/{id}/staffing-impact")
    public TeamLeaveCalendar.Impact impact(@PathVariable int id, @AuthenticationPrincipal UserPrincipal user) {
        return calendar.impact(user, id);
    }

    public record Minimum(Integer minimum, Integer expected) {}
    @PutMapping("/calendar/{department}/minimum")
    public void minimum(@PathVariable int department, @RequestBody Minimum request, @AuthenticationPrincipal UserPrincipal user) {
        admin(user);
        if (request.minimum() == null || request.expected() == null)
            throw new IllegalArgumentException("Enter a minimum between 0 and 9999.");
        calendar.minimum(department, request.minimum(), request.expected());
    }

    @GetMapping("/accrual/preview")
    public AccrualMonitor.Preview preview(@RequestParam String month, @AuthenticationPrincipal UserPrincipal user) {
        admin(user);
        return accrual.preview(month);
    }

    public record Posting(String month, String token) {}
    @PostMapping("/accrual/post")
    public Map<String,Object> post(@RequestBody Posting request, @AuthenticationPrincipal UserPrincipal user) {
        admin(user);
        if (request.month() == null || request.token() == null || request.token().isBlank())
            throw new IllegalArgumentException("Refresh the accrual preview before posting.");
        return accrual.manual(user.getUsername(), request.month(), request.token());
    }

    private static void admin(UserPrincipal user) {
        if (user == null || !user.isAdminRole()) throw new AccessDeniedException("Administrator access is required.");
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<?> badInput(IllegalArgumentException ex) {
        return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
    }

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<?> conflict(ResponseStatusException ex) {
        return ResponseEntity.status(ex.getStatusCode()).body(Map.of("message", ex.getReason()));
    }
}
