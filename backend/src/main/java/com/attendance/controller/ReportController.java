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

@RestController
@RequestMapping("/api")
public class ReportController {

    @Autowired
    private ReportService reportService;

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

    // Leave Application Printout PDF
    @GetMapping("/leave/{leaveAppId}/print")
    public ResponseEntity<byte[]> printLeaveApplication(@PathVariable Integer leaveAppId,
                                                       @RequestParam(defaultValue = "en") String lang,
                                                       @AuthenticationPrincipal UserPrincipal user) {
        try {
            byte[] pdf = reportService.generateLeavePrintPdf(leaveAppId, user, lang);
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"Leave_Application_" + leaveAppId + ".pdf\"")
                    .contentType(MediaType.APPLICATION_PDF)
                    .body(pdf);
        } catch (AccessDeniedException | ResponseStatusException ex) {
            throw ex;
        } catch (Exception ex) {
            return ResponseEntity.internalServerError().build();
        }
    }

    // Attendance Landscape Report PDF
    @GetMapping({"/reports/attendance/pdf", "/reports/summary/pdf"})
    public ResponseEntity<byte[]> printAttendancePdf(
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
            byte[] pdf = reportService.generateAttendancePdf(report, lang);
            String fileLabel = type.name() + "_" + report.from() + "_" + report.to();
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"Attendance_" + fileLabel + ".pdf\"")
                    .contentType(MediaType.APPLICATION_PDF)
                    .body(pdf);
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().build();
        } catch (AccessDeniedException ex) {
            throw ex;
        } catch (Exception ex) {
            return ResponseEntity.internalServerError().build();
        }
    }

    // Attendance Report Excel Export
    @GetMapping({"/reports/attendance/excel", "/reports/summary/excel"})
    public ResponseEntity<byte[]> exportAttendanceExcel(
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
            byte[] excel = reportService.exportAttendanceToExcel(report, lang);
            String fileLabel = type.name() + "_" + report.from() + "_" + report.to();
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"Attendance_" + fileLabel + ".xlsx\"")
                    .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                    .body(excel);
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
