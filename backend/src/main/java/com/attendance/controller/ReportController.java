package com.attendance.controller;

import com.attendance.security.UserPrincipal;
import com.attendance.service.LiveAttendanceReport;
import com.attendance.service.ReportService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.Date;
import java.util.Map;
import java.util.List;
import com.attendance.service.AttendanceExceptions;

@RestController
@RequestMapping("/api")
public class ReportController {

    @Autowired
    private ReportService reportService;
    @Autowired
    private AttendanceExceptions exceptions;

    @GetMapping("/reports/attendance/exceptions")
    public ResponseEntity<?> exceptions(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) Date fromDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) Date toDate,
            @AuthenticationPrincipal UserPrincipal user) {
        if (user == null || user.isEmployeeScoped()) throw new AccessDeniedException("Reviewer access is required.");
        try {
            return ResponseEntity.ok(exceptions.list(user, fromDate, toDate));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        }
    }


    private String resolveEffectiveEmpNo(String requestedEmpNo, UserPrincipal user) {
        if (user == null || user.isEmployeeScoped()) {
            if (user == null) throw new AccessDeniedException("Not authenticated.");
            if (user.getEmpNo() == null || user.getEmpNo().isBlank()) throw new AccessDeniedException("No employee is linked to this account.");
            return user.getEmpNo();
        }
        return (requestedEmpNo != null && !requestedEmpNo.trim().isEmpty() && !"ALL".equalsIgnoreCase(requestedEmpNo.trim()))
                ? requestedEmpNo.trim()
                : null;
    }

    @GetMapping("/reports/attendance")
    public ResponseEntity<?> attendanceReport(
            @RequestParam(defaultValue = "DETAIL") LiveAttendanceReport.Type type,
            @RequestParam(required = false) String empNo,
            @RequestParam(required = false) Integer deptCode,
            @RequestParam(required = false) Integer locCode,
            @RequestParam(required = false) String jrsrInd,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) Date fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) Date toDate,
            @AuthenticationPrincipal UserPrincipal user) {
        try {
            return ResponseEntity.ok(reportService.attendanceReport(type, resolveEffectiveEmpNo(empNo, user),
                    deptCode, locCode, jrsrInd, fromDate, toDate));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        }
    }

    @GetMapping("/leave/{leaveAppId}/print")
    public ResponseEntity<byte[]> printLeaveForm(@PathVariable Integer leaveAppId,
                                                @RequestParam(defaultValue = "false") boolean resumption,
                                                @AuthenticationPrincipal UserPrincipal user) {
        try {
            byte[] pdf = reportService.generateLeavePrintPdf(leaveAppId, user, resumption);
            String form = resumption ? "Leave_Resumption_" : "Leave_Application_";
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + form + leaveAppId + ".pdf\"")
                    .contentType(MediaType.APPLICATION_PDF)
                    .body(pdf);
        } catch (AccessDeniedException | ResponseStatusException ex) {
            throw ex;
        } catch (Exception ex) {
            return ResponseEntity.internalServerError().build();
        }
    }

    // Attendance Landscape Report PDF
    @RequestMapping(path = {"/reports/attendance/pdf", "/reports/summary/pdf"},
            method = {RequestMethod.GET, RequestMethod.POST})
    public ResponseEntity<byte[]> printAttendancePdf(
            @RequestBody(required = false) List<Integer> employeeIds,
            @RequestParam(defaultValue = "DETAIL") LiveAttendanceReport.Type type,
            @RequestParam(required = false) String empNo,
            @RequestParam(required = false) Integer deptCode,
            @RequestParam(required = false) Integer locCode,
            @RequestParam(required = false) String jrsrInd,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) Date startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) Date endDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) Date fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) Date toDate,
            @AuthenticationPrincipal UserPrincipal user) {
        try {
            String targetEmpNo = resolveEffectiveEmpNo(empNo, user);
            var report = reportService.attendanceReport(LiveAttendanceReport.Type.DETAIL, targetEmpNo, deptCode, locCode, jrsrInd,
                    startDate != null ? startDate : fromDate, endDate != null ? endDate : toDate);
            report = LiveAttendanceReport.forExport(report, type, employeeIds);
            byte[] pdf = reportService.generateAttendancePdf(report);
            String fileLabel = report.from() + "_" + report.to();
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"Attendance_" + fileLabel + ".pdf\"")
                    .contentType(MediaType.APPLICATION_PDF)
                    .body(pdf);
        } catch (IllegalStateException ex) {
            return ResponseEntity.status(409).build();
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().build();
        } catch (AccessDeniedException ex) {
            throw ex;
        } catch (Exception ex) {
            return ResponseEntity.internalServerError().build();
        }
    }

    // Attendance Report Excel Export
    @RequestMapping(path = {"/reports/attendance/excel", "/reports/summary/excel"},
            method = {RequestMethod.GET, RequestMethod.POST})
    public ResponseEntity<byte[]> exportAttendanceExcel(
            @RequestBody(required = false) List<Integer> employeeIds,
            @RequestParam(defaultValue = "en") String lang,
            @RequestParam(defaultValue = "DETAIL") LiveAttendanceReport.Type type,
            @RequestParam(required = false) String empNo,
            @RequestParam(required = false) Integer deptCode,
            @RequestParam(required = false) Integer locCode,
            @RequestParam(required = false) String jrsrInd,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) Date startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) Date endDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) Date fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) Date toDate,
            @AuthenticationPrincipal UserPrincipal user) {
        try {
            String targetEmpNo = resolveEffectiveEmpNo(empNo, user);
            var report = reportService.attendanceReport(type, targetEmpNo, deptCode, locCode, jrsrInd,
                    startDate != null ? startDate : fromDate, endDate != null ? endDate : toDate);
            report = LiveAttendanceReport.forExport(report, type, employeeIds);
            byte[] excel = reportService.exportAttendanceToExcel(report, lang);
            String fileLabel = type.name() + "_" + report.from() + "_" + report.to();
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"Attendance_" + fileLabel + ".xlsx\"")
                    .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                    .body(excel);
        } catch (IllegalStateException ex) {
            return ResponseEntity.status(409).build();
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().build();
        } catch (AccessDeniedException ex) {
            throw ex;
        } catch (Exception ex) {
            return ResponseEntity.internalServerError().build();
        }
    }

    // Attendance Enquiry Records List (JSON) - supports AR, IO, IN, OUT, O, P
    @GetMapping("/reports/enquiry")
    public ResponseEntity<?> getAttendanceEnquiry(
            @RequestParam(required = false) String empNo,
            @RequestParam(required = false) Integer deptCode,
            @RequestParam(required = false) Integer locCode,
            @RequestParam(required = false) String jrsrInd,
            @RequestParam(required = false) String filterType,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) Date fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) Date toDate,
            @AuthenticationPrincipal UserPrincipal user) {
        try {
            String targetEmpNo = resolveEffectiveEmpNo(empNo, user);
            if (filterType != null && !filterType.trim().isEmpty() && !"AR".equalsIgnoreCase(filterType.trim())) {
                return ResponseEntity.ok(reportService.getTransactionEnquiryList(targetEmpNo, deptCode, locCode, jrsrInd, filterType.trim(), fromDate, toDate));
            }
            return ResponseEntity.ok(reportService.getAttendanceEnquiryList(targetEmpNo, deptCode, locCode, jrsrInd, fromDate, toDate));
        } catch (AccessDeniedException ex) {
            throw ex;
        } catch (Exception ex) {
            return ResponseEntity.internalServerError().body(Map.of("message", "The report could not be generated."));
        }
    }

    // Dedicated endpoint for Legacy Enquiry / Dept-wise Attendance modes (IO, IN, OUT, O, P)
    @GetMapping("/reports/transactions")
    public ResponseEntity<?> getTransactionEnquiry(
            @RequestParam(required = false) String empNo,
            @RequestParam(required = false) Integer deptCode,
            @RequestParam(required = false) Integer locCode,
            @RequestParam(required = false) String jrsrInd,
            @RequestParam(required = false, defaultValue = "IO") String filterType,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) Date fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) Date toDate,
            @AuthenticationPrincipal UserPrincipal user) {
        try {
            String targetEmpNo = resolveEffectiveEmpNo(empNo, user);
            return ResponseEntity.ok(reportService.getTransactionEnquiryList(targetEmpNo, deptCode, locCode, jrsrInd, filterType, fromDate, toDate));
        } catch (AccessDeniedException ex) {
            throw ex;
        } catch (Exception ex) {
            return ResponseEntity.internalServerError().body(Map.of("message", "The report could not be generated."));
        }
    }
}
