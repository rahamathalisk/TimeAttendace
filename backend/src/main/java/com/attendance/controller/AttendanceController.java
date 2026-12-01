package com.attendance.controller;

import com.attendance.dto.DepartmentAttendanceStatusDto;
import com.attendance.entity.TAEmployee;
import com.attendance.entity.TATimeAttendData;
import com.attendance.entity.TATimeAttendEntry;
import com.attendance.entity.TATimeAttendSummry;
import com.attendance.security.UserPrincipal;
import com.attendance.service.AttendanceService;
import com.attendance.service.MasterService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.sql.SQLException;
import java.text.SimpleDateFormat;
import java.util.*;

@RestController
@RequestMapping("/api/attendance")
public class AttendanceController {

    @Autowired
    private AttendanceService attendanceService;

    @Autowired
    private MasterService masterService;

    private boolean isAdmin(UserPrincipal user) {
        return user != null && user.getRole() != null && user.getRole() == 2;
    }

    private boolean isAdminOrManager(UserPrincipal user) {
        return user != null && user.getRole() != null && (user.getRole() == 2 || user.getRole() == 3);
    }

    private ResponseEntity<?> forbiddenResponse() {
        return ResponseEntity.status(403).body(Map.of("message", "Access denied: Insufficient privileges."));
    }

    // Search punches log
    @GetMapping("/punches")
    public List<TATimeAttendData> searchPunches(
            @RequestParam(required = false) String empNo,
            @RequestParam(required = false) Integer shop,
            @RequestParam(required = false) Integer location,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) Date fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) Date toDate,
            @RequestParam(required = false) Integer inOrOut,
            @AuthenticationPrincipal UserPrincipal user) {
        String effectiveEmpNo = empNo;
        if (user != null && user.getRole() != null && user.getRole() == 1) {
            effectiveEmpNo = user.getEmpNo();
        }
        return attendanceService.searchPunchedDetails(effectiveEmpNo, shop, location, fromDate, toDate, inOrOut);
    }

    // Submit missed punch / permission / out duty entry (handles both /entries and /manual-entry)
    @PostMapping({"/entries", "/manual-entry"})
    public ResponseEntity<?> createAttendanceEntry(
            @RequestBody Map<String, Object> body,
            @AuthenticationPrincipal UserPrincipal userPrincipal) {
        if (!isAdmin(userPrincipal)) {
            return forbiddenResponse();
        }
        try {
            String username = userPrincipal != null ? userPrincipal.getUsername() : "ADMIN";
            TATimeAttendEntry entry = attendanceService.saveManualAdjustment(body, username);

            SimpleDateFormat df = new SimpleDateFormat("yyyy-MM-dd");
            SimpleDateFormat tf = new SimpleDateFormat("HH:mm");

            String frontendType = "IN";
            if ("1".equals(entry.getTransactionType())) frontendType = "IN";
            else if ("2".equals(entry.getTransactionType())) frontendType = "OUT";
            else if ("P".equalsIgnoreCase(entry.getTransactionType())) frontendType = "PERMISSION";
            else if ("C".equalsIgnoreCase(entry.getTransactionType()) || "O".equalsIgnoreCase(entry.getTransactionType())) frontendType = "OUT_DUTY";

            Map<String, Object> resp = new LinkedHashMap<>();
            resp.put("entryId", entry.getDocNo());
            resp.put("docNo", entry.getDocNo());
            resp.put("empNo", entry.getEmpNo());
            resp.put("empSeq", entry.getEmpSeq());
            resp.put("entryDate", entry.getTransactionDate() != null ? df.format(entry.getTransactionDate()) : "");
            resp.put("entryTime", entry.getTransactionTime() != null ? tf.format(entry.getTransactionTime()) : "");
            resp.put("entryTimeTo", entry.getTransactionTimeTo() != null ? tf.format(entry.getTransactionTimeTo()) : "");
            resp.put("noOfHrs", entry.getNoOfHrs());
            resp.put("workLocation", entry.getWorkLocation());
            resp.put("entryType", frontendType);
            resp.put("reason", entry.getRemarks());
            resp.put("remarks", entry.getRemarks());
            resp.put("status", entry.getStatus());

            return ResponseEntity.ok(resp);
        } catch (Exception ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        }
    }

    // Delete manual adjustment entry
    @DeleteMapping({"/entries/{docNo}", "/manual-entries/{docNo}"})
    public ResponseEntity<?> deleteAttendanceEntry(
            @PathVariable Integer docNo,
            @AuthenticationPrincipal UserPrincipal userPrincipal) {
        if (!isAdmin(userPrincipal)) {
            return forbiddenResponse();
        }
        attendanceService.deleteManualAdjustment(docNo);
        return ResponseEntity.ok(Map.of("message", "Adjustment entry deleted successfully"));
    }

    // Search entries (handles both /entries and /manual-entries)
    @GetMapping({"/entries", "/manual-entries"})
    public List<Map<String, Object>> searchEntries(
            @RequestParam(required = false) String empNo,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) Date fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) Date toDate,
            @AuthenticationPrincipal UserPrincipal user) {
        String effectiveEmpNo = empNo;
        if (user != null && user.getRole() != null && user.getRole() == 1) {
            effectiveEmpNo = user.getEmpNo();
        }
        List<TATimeAttendEntry> entries = attendanceService.searchAttendanceEntries(effectiveEmpNo, type, fromDate, toDate);
        List<Map<String, Object>> list = new ArrayList<>();
        SimpleDateFormat df = new SimpleDateFormat("yyyy-MM-dd");
        SimpleDateFormat tf = new SimpleDateFormat("HH:mm");

        Map<String, TAEmployee> empCache = new HashMap<>();

        for (TATimeAttendEntry e : entries) {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("entryId", e.getDocNo());
            map.put("docNo", e.getDocNo());
            map.put("empNo", e.getEmpNo());
            map.put("empSeq", e.getEmpSeq());

            if (e.getEmpNo() != null) {
                TAEmployee emp = empCache.computeIfAbsent(e.getEmpNo(), k -> masterService.getEmployeeByEmpNo(k).orElse(null));
                map.put("empName", emp != null ? emp.getEmpName() : ("Employee #" + e.getEmpNo()));
                map.put("deptName", emp != null && emp.getDeptName() != null ? emp.getDeptName() : "-");
            }

            map.put("entryDate", e.getTransactionDate() != null ? df.format(e.getTransactionDate()) : "-");
            map.put("entryTime", e.getTransactionTime() != null ? tf.format(e.getTransactionTime()) : "-");
            map.put("entryTimeTo", e.getTransactionTimeTo() != null ? tf.format(e.getTransactionTimeTo()) : "-");
            map.put("noOfHrs", e.getNoOfHrs() != null ? e.getNoOfHrs() : "-");
            map.put("workLocation", e.getWorkLocation() != null ? e.getWorkLocation() : "-");

            String frontendType = "IN";
            if ("1".equals(e.getTransactionType())) frontendType = "IN";
            else if ("2".equals(e.getTransactionType())) frontendType = "OUT";
            else if ("P".equalsIgnoreCase(e.getTransactionType())) frontendType = "PERMISSION";
            else if ("C".equalsIgnoreCase(e.getTransactionType()) || "O".equalsIgnoreCase(e.getTransactionType())) frontendType = "OUT_DUTY";

            map.put("entryType", frontendType);
            map.put("reason", e.getRemarks());
            map.put("remarks", e.getRemarks());
            map.put("status", e.getStatus());
            list.add(map);
        }
        return list;
    }

    // Query daily attendance summary
    @GetMapping("/summary")
    public List<TATimeAttendSummry> getAttendanceSummary(
            @RequestParam String empNo,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) Date startDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) Date endDate,
            @AuthenticationPrincipal UserPrincipal user) {
        String effectiveEmpNo = (user != null && user.getRole() != null && user.getRole() == 1) ? user.getEmpNo() : empNo;
        return attendanceService.getAttendanceSummary(effectiveEmpNo, startDate, endDate);
    }

    // Run attendance calculation procedure (handles both /calculate and /process-daily)
    @PostMapping({"/calculate", "/process-daily"})
    public ResponseEntity<?> runAttendanceScheduler(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) Date runDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) Date date,
            @AuthenticationPrincipal UserPrincipal user) {
        if (!isAdminOrManager(user)) {
            return forbiddenResponse();
        }
        try {
            Date targetDate = runDate != null ? runDate : (date != null ? date : new Date());
            attendanceService.executeAttendanceCalculation(targetDate);
            return ResponseEntity.ok(Map.of("message", "Attendance calculation completed successfully"));
        } catch (Exception ex) {
            for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
                if (cause instanceof SQLException sql && sql.getErrorCode() == 1305) {
                    return ResponseEntity.status(503).body(Map.of("message",
                            "Daily attendance calculation requires the MySQL procedure "
                                    + attendanceService.getAttendanceProcedure() + "."));
                }
            }
            throw ex;
        }
    }

    // Department-wise live headcount metrics
    @GetMapping("/dept-status")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    public List<DepartmentAttendanceStatusDto> getDepartmentStatus(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) Date date) {
        if (date == null) {
            date = new Date();
        }
        return attendanceService.getDepartmentAttendanceMetrics(date);
    }

    // Mobile Registrations List (Legacy user-deletion.xhtml)
    @GetMapping("/mobile-registrations")
    @PreAuthorize("hasRole('ADMIN')")
    public List<Map<String, Object>> getMobileRegistrations(@RequestParam(required = false) String empNo) {
        return attendanceService.getMobileRegistrations(empNo);
    }

    // Register / Update Mobile Device Registration
    @PostMapping("/mobile-registrations")
    public ResponseEntity<?> saveMobileRegistration(
            @RequestBody Map<String, Object> body,
            @AuthenticationPrincipal UserPrincipal userPrincipal) {
        if (!isAdmin(userPrincipal)) {
            return forbiddenResponse();
        }
        return ResponseEntity.ok(attendanceService.saveMobileRegistration(body));
    }

    // User Device Reset (handles both /users/{empNo}/reset-device and /mobile-registrations/{empNo}/reset)
    @PostMapping({"/users/{empNo}/reset-device", "/mobile-registrations/{empNo}/reset"})
    public ResponseEntity<?> resetDevice(
            @PathVariable String empNo,
            @RequestParam(required = false) String reason,
            @RequestBody(required = false) Map<String, Object> body,
            @AuthenticationPrincipal UserPrincipal userPrincipal) {
        if (!isAdmin(userPrincipal)) {
            return forbiddenResponse();
        }
        String remarks = reason;
        if (remarks == null && body != null && body.get("reason") != null) {
            remarks = body.get("reason").toString();
        }
        if (remarks == null && body != null && body.get("remarks") != null) {
            remarks = body.get("remarks").toString();
        }
        String adminUser = userPrincipal != null ? userPrincipal.getUsername() : "ADMIN";
        attendanceService.resetMobileDeviceBinding(empNo, remarks, adminUser);
        return ResponseEntity.ok(Map.of("message", "Mobile device binding cleared successfully for employee " + empNo));
    }

    // Delete Mobile Registration (Legacy user-deletion.xhtml delete button)
    @DeleteMapping("/mobile-registrations/{empNo}")
    public ResponseEntity<?> deleteMobileRegistration(
            @PathVariable String empNo,
            @RequestParam(required = false) String reason,
            @AuthenticationPrincipal UserPrincipal userPrincipal) {
        if (!isAdmin(userPrincipal)) {
            return forbiddenResponse();
        }
        String adminUser = userPrincipal != null ? userPrincipal.getUsername() : "ADMIN";
        attendanceService.deleteMobileDeviceRegistration(empNo, reason, adminUser);
        return ResponseEntity.ok(Map.of("message", "Mobile registration deleted and logged successfully for employee " + empNo));
    }

    // Single user role details by Employee No or User ID
    @GetMapping("/users/{empNo}/role-details")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> getUserRoleDetails(@PathVariable String empNo) {
        try {
            return ResponseEntity.ok(attendanceService.getUserRoleDetails(empNo));
        } catch (Exception ex) {
            return ResponseEntity.status(404).body(Map.of("message", ex.getMessage()));
        }
    }

    // List all users and assigned roles
    @GetMapping("/users/roles")
    @PreAuthorize("hasRole('ADMIN')")
    public List<Map<String, Object>> getAllUserRoles() {
        return attendanceService.getAllUserRoles();
    }

    // Assign Role (supports both ?role=... param and JSON { "role": 2 })
    @PutMapping("/users/{empNo}/role")
    public ResponseEntity<?> assignRole(
            @PathVariable String empNo,
            @RequestParam(required = false) Integer role,
            @RequestBody(required = false) Map<String, Object> body,
            @AuthenticationPrincipal UserPrincipal userPrincipal) {
        if (!isAdmin(userPrincipal)) {
            return forbiddenResponse();
        }
        try {
            Integer targetRole = role;
            if (targetRole == null && body != null && body.containsKey("role")) {
                Object r = body.get("role");
                if (r instanceof Number) {
                    targetRole = ((Number) r).intValue();
                } else if (r != null) {
                    targetRole = Integer.parseInt(r.toString());
                }
            }
            if (targetRole == null || targetRole < 1 || targetRole > 3) {
                return ResponseEntity.badRequest().body(Map.of("message", "Please select a role (1: User, 2: Admin, 3: Manager)"));
            }
            String adminUser = userPrincipal != null ? userPrincipal.getUsername() : "ADMIN";
            attendanceService.assignUserRole(empNo, targetRole, adminUser);
            return ResponseEntity.ok(Map.of("message", "Saved Successfully!"));
        } catch (Exception ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        }
    }
}
