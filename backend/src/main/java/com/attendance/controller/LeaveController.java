package com.attendance.controller;

import com.attendance.dto.LeaveActionRequest;
import com.attendance.dto.LeaveApplyRequest;
import com.attendance.dto.LeaveBalanceRequest;
import com.attendance.dto.LeaveResumptionRequest;
import com.attendance.entity.TALeaveAccrualLog;
import com.attendance.entity.TALeaveActionLog;
import com.attendance.entity.TALeaveApply;
import com.attendance.entity.TALeaveBalance;
import com.attendance.entity.TALeaveType;
import com.attendance.security.UserPrincipal;
import com.attendance.service.LeaveService;
import com.attendance.service.AccrualMonitor;
import com.attendance.service.YearEndLeaveReview;
import com.attendance.service.LeaveBalanceHistory;
import com.attendance.service.LeaveRequestDetailsService;
import com.attendance.service.LeaveWorkflowService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/leave")
public class LeaveController {

    @Autowired
    private LeaveService leaveService;
    @Autowired
    private AccrualMonitor accrualMonitor;
    @Autowired
    private YearEndLeaveReview yearEnd;
    @Autowired
    private LeaveRequestDetailsService requestDetails;
    @Autowired
    private LeaveWorkflowService workflow;
    @Autowired
    private LeaveBalanceHistory balanceHistory;

    private boolean isManagerOrAdmin(UserPrincipal userPrincipal) {
        if (userPrincipal == null) return false;
        Integer role = userPrincipal.getRole();
        return role != null && (role == 2 || role == 3);
    }

    private boolean isAdmin(UserPrincipal userPrincipal) {
        return userPrincipal != null && userPrincipal.isAdminRole();
    }

    private String resolveEffectiveEmpNo(String requestedEmpNo, UserPrincipal userPrincipal) {
        if (userPrincipal == null) {
            throw new AccessDeniedException("Not authenticated.");
        }
        if (isManagerOrAdmin(userPrincipal) && requestedEmpNo != null && !requestedEmpNo.trim().isEmpty()) {
            return requestedEmpNo.trim();
        }
        String own = userPrincipal.getEmpNo();
        if (own == null || own.isBlank()) {
            throw new AccessDeniedException("No employee is linked to this account.");
        }
        return own;
    }

    // Get Active Leave Types
    @GetMapping("/types")
    public List<TALeaveType> getLeaveTypes() {
        return leaveService.getActiveLeaveTypes();
    }

    @GetMapping("/application-types")
    public List<LeaveService.ApplicationLeaveType> getApplicationLeaveTypes() {
        return leaveService.getApplicationLeaveTypes();
    }

    @GetMapping("/application-context")
    public LeaveRequestDetailsService.EmployeeDetails applicationContext(@RequestParam(required = false) String empNo,
            @AuthenticationPrincipal UserPrincipal user) {
        return requestDetails.employeeDetails(resolveEffectiveEmpNo(empNo, user));
    }

    @GetMapping("/{leaveAppId}/request-details")
    public LeaveRequestDetailsService.Details requestDetails(@PathVariable Integer leaveAppId,
            @AuthenticationPrincipal UserPrincipal user) {
        return leaveService.getRequestDetails(leaveAppId, user);
    }

    @GetMapping("/{leaveAppId}/approval-chain")
    public List<LeaveWorkflowService.RequestApprovalStep> requestApprovalChain(@PathVariable Integer leaveAppId,
            @RequestParam LeaveWorkflowService.Type type, @AuthenticationPrincipal UserPrincipal user) {
        TALeaveApply app = leaveService.getLeaveApplication(leaveAppId, user);
        return workflow.getRequestApprovalChain(app, type, user);
    }

    @GetMapping("/{leaveAppId}/attachment")
    public ResponseEntity<byte[]> downloadAttachment(@PathVariable Integer leaveAppId,
            @AuthenticationPrincipal UserPrincipal user) {
        leaveService.getLeaveApplication(leaveAppId, user);
        var attachment = requestDetails.attachment(leaveAppId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(attachment.name(), StandardCharsets.UTF_8).build().toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .contentType(MediaType.parseMediaType(attachment.type()))
                .body(attachment.bytes());
    }



    @GetMapping("/year-end")
    public ResponseEntity<?> yearEnd(@RequestParam int year, @AuthenticationPrincipal UserPrincipal user) {
        if (!isAdmin(user)) return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        try {
            return ResponseEntity.ok(yearEnd.list(year));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        }
    }

    @PostMapping("/year-end/approve")
    public ResponseEntity<?> approveDifference(@RequestBody YearEndLeaveReview.Decision decision,
                                                @AuthenticationPrincipal UserPrincipal user) {
        if (!isAdmin(user)) return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        try {
            yearEnd.approve(decision, user.getUsername());
            return ResponseEntity.noContent().build();
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        } catch (IllegalStateException ex) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message", ex.getMessage()));
        }
    }

    @GetMapping("/balances")
    public List<TALeaveBalance> getBalancesQuery(
            @RequestParam(required = false) String empNo,
            @RequestParam(required = false) Integer year,
            @AuthenticationPrincipal UserPrincipal userPrincipal) {
        String targetEmp = resolveEffectiveEmpNo(empNo, userPrincipal);
        return leaveService.getEmployeeBalances(targetEmp, year);
    }

    @GetMapping("/balances/{empNo}")
    public List<TALeaveBalance> getBalances(
            @PathVariable String empNo,
            @RequestParam(required = false) Integer year,
            @AuthenticationPrincipal UserPrincipal userPrincipal) {
        String targetEmp = resolveEffectiveEmpNo(empNo, userPrincipal);
        return leaveService.getEmployeeBalances(targetEmp, year);
    }

    // Enter / Adjust Employee Leave Balance (Initial Setup or Balance Adjustment)
    @PostMapping("/balances")
    public ResponseEntity<?> saveBalance(
            @RequestBody LeaveBalanceRequest req,
            @AuthenticationPrincipal UserPrincipal userPrincipal) {
        if (!isAdmin(userPrincipal)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("message", "Access denied: Administrator role is required to update leave balances."));
        }
        try {
            String username = userPrincipal.getUsername();
            TALeaveBalance balance = leaveService.saveOrUpdateBalance(req, username);
            return ResponseEntity.ok(balance);
        } catch (Exception ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        }
    }

    public record AccrualRateRequest(java.math.BigDecimal monthlyAccrualDays) {}

    @GetMapping("/accrual/schedule")
    public ResponseEntity<?> accrualSchedule(@AuthenticationPrincipal UserPrincipal user) {
        if (!isAdmin(user)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", "Administrator access is required."));
        }
        return ResponseEntity.ok(leaveService.accrualSchedule());
    }

    @PutMapping("/accrual/rate")
    public ResponseEntity<?> updateAccrualRate(@RequestBody AccrualRateRequest request,
                                               @AuthenticationPrincipal UserPrincipal user) {
        if (!isAdmin(user)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", "Administrator access is required."));
        }
        try {
            return ResponseEntity.ok(Map.of("monthlyAccrualDays", leaveService.updateAnnualAccrualRate(request.monthlyAccrualDays())));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        }
    }

    @PostMapping("/accrual/run-monthly")
    public ResponseEntity<?> runMonthlyAccrual(
            @RequestParam(required = false) String month,
            @AuthenticationPrincipal UserPrincipal userPrincipal) {
        if (!isAdmin(userPrincipal)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("message", "Access denied: Administrator role is required to run monthly accrual."));
        }
        try {
            String username = userPrincipal.getUsername();
            Map<String, Object> summary = accrualMonitor.manual(username, month, null);
            if (Boolean.TRUE.equals(summary.get("configurationRequired"))) {
                return ResponseEntity.status(HttpStatus.CONFLICT).body(summary);
            }
            return ResponseEntity.ok(summary);
        } catch (Exception ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        }
    }

    @GetMapping("/balance-history")
    public List<LeaveBalanceHistory.Movement> balanceHistory(
            @RequestParam(required = false) String empNo, @RequestParam int year,
            @AuthenticationPrincipal UserPrincipal user) {
        return balanceHistory.forEmployee(resolveEffectiveEmpNo(empNo, user), year);
    }

    // Get Kuwait Labour Law Accrual & >90 Days Excess Tracking Logs
    @GetMapping("/accrual/logs")
    public List<TALeaveAccrualLog> getAccrualLogs(
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) String empNo,
            @AuthenticationPrincipal UserPrincipal userPrincipal) {
        String targetEmp = resolveEffectiveEmpNo(empNo, userPrincipal);
        return leaveService.getAccrualLogs(targetEmp, year);
    }

    // Apply for Leave
    @PostMapping(value = "/apply", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> applyForLeave(
            @RequestBody LeaveApplyRequest req,
            @AuthenticationPrincipal UserPrincipal userPrincipal) {
        return applyForLeave(req, null, userPrincipal);
    }

    @PostMapping(value = "/apply", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> applyForLeave(@RequestPart("request") LeaveApplyRequest req,
            @RequestPart(value = "attachment", required = false) MultipartFile attachment,
            @AuthenticationPrincipal UserPrincipal userPrincipal) {
        try {
            String username = userPrincipal != null ? userPrincipal.getUsername() : "SYSTEM";
            req.setEmpNo(resolveEffectiveEmpNo(req.getEmpNo(), userPrincipal));
            TALeaveApply app = leaveService.applyLeave(req, username, attachment);
            return ResponseEntity.ok(app);
        } catch (Exception ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        }
    }

    // Pending Approvals Inbox (for Manager / Admin)
    @GetMapping("/pending-approvals")
    public List<TALeaveApply> getPendingApprovals(@AuthenticationPrincipal UserPrincipal userPrincipal) {
        if (!isManagerOrAdmin(userPrincipal)) {
            return Collections.emptyList();
        }
        return leaveService.getPendingApprovals(userPrincipal);
    }

    // Pending Resumptions Inbox (for Manager / Admin)
    @GetMapping("/pending-resumptions")
    public List<TALeaveApply> getPendingResumptions(@AuthenticationPrincipal UserPrincipal userPrincipal) {
        if (!isManagerOrAdmin(userPrincipal)) {
            return Collections.emptyList();
        }
        return leaveService.getPendingResumptions(userPrincipal);
    }

    // Submit Leave Resumption
    @PostMapping("/{leaveAppId:\\d+}/resumption")
    public ResponseEntity<?> submitResumption(
            @PathVariable Integer leaveAppId,
            @RequestBody LeaveResumptionRequest req,
            @AuthenticationPrincipal UserPrincipal userPrincipal) {
        leaveService.getLeaveApplication(leaveAppId, userPrincipal);
        try {
            String username = userPrincipal != null ? userPrincipal.getUsername() : "SYSTEM";
            String empName = userPrincipal != null ? userPrincipal.getName() : "Employee";
            TALeaveApply app = leaveService.submitResumption(leaveAppId, req, username, empName);
            return ResponseEntity.ok(app);
        } catch (Exception ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        }
    }

    // Approve Resumption
    @PostMapping("/{leaveAppId:\\d+}/resumption/approve")
    public ResponseEntity<?> approveResumption(
            @PathVariable Integer leaveAppId,
            @RequestBody(required = false) LeaveResumptionRequest req,
            @AuthenticationPrincipal UserPrincipal userPrincipal) {
        if (!isManagerOrAdmin(userPrincipal)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("message", "Access denied: Manager or Admin role is required to approve resumptions."));
        }
        try {
            if (req == null) {
                req = new LeaveResumptionRequest();
            }
            req.setAction("APPROVE");
            TALeaveApply app = leaveService.processResumptionApproval(leaveAppId, req, userPrincipal);
            return ResponseEntity.ok(app);
        } catch (AccessDeniedException ex) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", ex.getMessage()));
        } catch (Exception ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        }
    }

    // Reject Resumption
    @PostMapping("/{leaveAppId:\\d+}/resumption/reject")
    public ResponseEntity<?> rejectResumption(
            @PathVariable Integer leaveAppId,
            @RequestBody(required = false) LeaveResumptionRequest req,
            @AuthenticationPrincipal UserPrincipal userPrincipal) {
        if (!isManagerOrAdmin(userPrincipal)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("message", "Access denied: Manager or Admin role is required to reject resumptions."));
        }
        try {
            if (req == null) {
                req = new LeaveResumptionRequest();
            }
            req.setAction("REJECT");
            TALeaveApply app = leaveService.processResumptionApproval(leaveAppId, req, userPrincipal);
            return ResponseEntity.ok(app);
        } catch (AccessDeniedException ex) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", ex.getMessage()));
        } catch (Exception ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        }
    }

    // Applications list with optional empNo
    @GetMapping("/applications")
    public List<TALeaveApply> getApplications(
            @RequestParam(required = false) String empNo,
            @AuthenticationPrincipal UserPrincipal userPrincipal) {
        String targetEmp = resolveEffectiveEmpNo(empNo, userPrincipal);
        return leaveService.getEmployeeApplications(targetEmp);
    }

    // Employee's Own Application History
    @GetMapping("/my-applications")
    public List<TALeaveApply> getMyApplications(@AuthenticationPrincipal UserPrincipal userPrincipal) {
        String empNo = resolveEffectiveEmpNo(null, userPrincipal);
        return leaveService.getEmployeeApplications(empNo);
    }

    // Employee's Application History by EmpNo
    @GetMapping("/applications/{empNo}")
    public List<TALeaveApply> getApplicationsByEmpNo(
            @PathVariable String empNo,
            @AuthenticationPrincipal UserPrincipal userPrincipal) {
        String targetEmp = resolveEffectiveEmpNo(empNo, userPrincipal);
        return leaveService.getEmployeeApplications(targetEmp);
    }

    // Application Details
    @GetMapping("/{leaveAppId:\\d+}")
    public TALeaveApply getLeaveDetails(@PathVariable Integer leaveAppId,
                                      @AuthenticationPrincipal UserPrincipal user) {
        return leaveService.getLeaveApplication(leaveAppId, user);
    }

    // Action Logs
    @GetMapping("/{leaveAppId:\\d+}/logs")
    public List<TALeaveActionLog> getActionLogs(@PathVariable Integer leaveAppId,
                                              @AuthenticationPrincipal UserPrincipal user) {
        leaveService.getLeaveApplication(leaveAppId, user);
        return leaveService.getActionLogs(leaveAppId);
    }

    @GetMapping("/{leaveAppId:\\d+}/action-logs")
    public List<TALeaveActionLog> getActionLogsAlias(@PathVariable Integer leaveAppId,
                                                   @AuthenticationPrincipal UserPrincipal user) {
        return getActionLogs(leaveAppId, user);
    }

    // Employee cancels their own pending application
    @PostMapping("/{leaveAppId:\\d+}/cancel")
    public ResponseEntity<?> cancelOwnLeave(
            @PathVariable Integer leaveAppId,
            @AuthenticationPrincipal UserPrincipal userPrincipal) {
        try {
            return ResponseEntity.ok(leaveService.cancelOwnPending(leaveAppId, userPrincipal));
        } catch (AccessDeniedException ex) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", ex.getMessage()));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        }
    }

    // Approve Leave Directly
    @PostMapping("/{leaveAppId:\\d+}/approve")
    public ResponseEntity<?> approveLeave(
            @PathVariable Integer leaveAppId,
            @RequestParam(required = false) String comments,
            @RequestBody(required = false) LeaveActionRequest decision,
            @AuthenticationPrincipal UserPrincipal userPrincipal) {
        if (!isManagerOrAdmin(userPrincipal)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("message", "Access denied: Manager or Admin role is required to approve leave requests."));
        }
        try {
            LeaveActionRequest req = new LeaveActionRequest();
            req.setActionType("APPROVE");
            req.setComments(decision != null && decision.getComments() != null ? decision.getComments() : comments);
            TALeaveApply app = leaveService.processApproval(leaveAppId, req, userPrincipal);
            return ResponseEntity.ok(app);
        } catch (AccessDeniedException ex) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", ex.getMessage()));
        } catch (Exception ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        }
    }

    // Reject Leave Directly
    @PostMapping("/{leaveAppId:\\d+}/reject")
    public ResponseEntity<?> rejectLeave(
            @PathVariable Integer leaveAppId,
            @RequestParam(required = false) String comments,
            @RequestBody(required = false) LeaveActionRequest decision,
            @AuthenticationPrincipal UserPrincipal userPrincipal) {
        if (!isManagerOrAdmin(userPrincipal)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("message", "Access denied: Manager or Admin role is required to reject leave requests."));
        }
        try {
            LeaveActionRequest req = new LeaveActionRequest();
            req.setActionType("REJECT");
            req.setComments(decision != null && decision.getComments() != null ? decision.getComments() : comments);
            TALeaveApply app = leaveService.processApproval(leaveAppId, req, userPrincipal);
            return ResponseEntity.ok(app);
        } catch (AccessDeniedException ex) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", ex.getMessage()));
        } catch (Exception ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        }
    }

    // Approve / Reject Leave Generic Action
    @PostMapping("/{leaveAppId:\\d+}/action")
    public ResponseEntity<?> processAction(
            @PathVariable Integer leaveAppId,
            @RequestBody LeaveActionRequest req,
            @AuthenticationPrincipal UserPrincipal userPrincipal) {
        if (!isManagerOrAdmin(userPrincipal)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("message", "Access denied: Manager or Admin role is required to process leave requests."));
        }
        try {
            TALeaveApply app = leaveService.processApproval(leaveAppId, req, userPrincipal);
            return ResponseEntity.ok(app);
        } catch (AccessDeniedException ex) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", ex.getMessage()));
        } catch (Exception ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        }
    }
}
