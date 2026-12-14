package com.attendance.service;

import com.attendance.entity.TALeaveApply;
import com.attendance.security.UserPrincipal;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class LeaveWorkflowService {
    public enum Type { LEAVE, RESUMPTION }

    public record Approver(String userId, String empNo, String name) {}
    public record ApprovalLevel(int level, String empNo, String name, String nameAr, boolean available) {}
    public record RequestApprovalStep(int level, String empNo, String name, String nameAr,
                                      String status, LocalDateTime decidedAt) {}
    private record AssignedApproval(String approverId, RequestApprovalStep step) {}
    private record Step(int number, String approver, String status) {}
    private record InboxStep(String approver, Integer number, int total) {}

    private final JdbcTemplate jdbc;
    private final ManualAudit audit;

    public LeaveWorkflowService(JdbcTemplate jdbc, ManualAudit audit) {
        this.jdbc = jdbc;
        this.audit = audit;
    }

    public List<Approver> getApprovers() {
        return jdbc.query("""
                SELECT r.USER_ID, r.EmpNo, COALESCE(e.EmpName, r.USER_ID)
                FROM ta_app_reg r
                JOIN ta_employee e ON e.EmpNo = r.EmpNo AND e.Status = 'A'
                WHERE r.STATUS = 'A' AND r.USER_ROLE IN (2, 3)
                ORDER BY 3, r.USER_ID
                """, (rs, row) -> new Approver(rs.getString(1), rs.getString(2), rs.getString(3)));
    }

    public List<String> getConfiguration(int employeeId) {
        return jdbc.queryForList("""
                SELECT APPROVER_USER_ID FROM ta_leave_workflow_config
                WHERE EMP_SEQ = ? ORDER BY STEP_NO
                """, String.class, employeeId);
    }

    public List<ApprovalLevel> getApprovalChain(int employeeId) {
        return jdbc.query("""
                SELECT w.STEP_NO, r.EMPNO,
                       COALESCE(NULLIF(e.EmpName, ''), NULLIF(r.NAME, ''), w.APPROVER_USER_ID) AS approver_name,
                       e.ArEmpName,
                       (r.STATUS = 'A' AND r.USER_ROLE IN (2, 3) AND e.Status = 'A') AS available
                FROM ta_leave_workflow_config w
                LEFT JOIN ta_app_reg r ON r.USER_ID = w.APPROVER_USER_ID
                LEFT JOIN ta_employee e ON e.EmpNo = r.EMPNO
                WHERE w.EMP_SEQ = ?
                ORDER BY w.STEP_NO
                """, (row, index) -> new ApprovalLevel(row.getInt("STEP_NO"), row.getString("EMPNO"),
                row.getString("approver_name"), row.getString("ArEmpName"), row.getBoolean("available")), employeeId);
    }

    public List<RequestApprovalStep> getRequestApprovalChain(int applicationId, Type type, UserPrincipal user) {
        List<AssignedApproval> steps = jdbc.query("""
                SELECT w.STEP_NO, w.APPROVER_USER_ID, r.EMPNO, w.STEP_STATUS, w.DECIDED_AT,
                       COALESCE(NULLIF(e.EmpName, ''), NULLIF(r.NAME, ''), w.APPROVER_USER_ID) AS approver_name,
                       e.ArEmpName
                FROM ta_leave_workflow_step w
                LEFT JOIN ta_app_reg r ON r.USER_ID = w.APPROVER_USER_ID
                LEFT JOIN ta_employee e ON e.EmpNo = r.EMPNO
                WHERE w.LEAVE_APP_ID = ? AND w.WORKFLOW_TYPE = ?
                ORDER BY w.STEP_NO
                """, (row, index) -> new AssignedApproval(row.getString("APPROVER_USER_ID"),
                new RequestApprovalStep(row.getInt("STEP_NO"), row.getString("EMPNO"),
                        row.getString("approver_name"), row.getString("ArEmpName"),
                        row.getString("STEP_STATUS"), row.getObject("DECIDED_AT", LocalDateTime.class))),
                applicationId, type.name());
        if (!user.isAdminRole() && steps.stream().noneMatch(step -> step.approverId().equalsIgnoreCase(user.getUsername()))
                && !steps.isEmpty()) {
            throw new AccessDeniedException("Access denied to this approval chain.");
        }
        return steps.stream().map(AssignedApproval::step).toList();
    }

    @Transactional
    public List<String> saveConfiguration(int employeeId, List<String> requested) {
        String employeeNumber = lockEmployee(employeeId);
        if (requested == null || requested.size() > 20) {
            throw new IllegalArgumentException("Provide up to 20 approval levels.");
        }
        Map<String, Approver> choices = new HashMap<>();
        getApprovers().forEach(approver -> choices.put(normalize(approver.userId()), approver));
        Set<String> seenUsers = new HashSet<>();
        Set<String> seenEmployees = new HashSet<>();
        List<String> approvers = new ArrayList<>();
        for (String userId : requested) {
            Approver approver = userId == null ? null : choices.get(normalize(userId.trim()));
            if (approver == null || employeeNumber.equalsIgnoreCase(approver.empNo())) {
                throw new IllegalArgumentException("Choose an active manager or administrator other than the employee.");
            }
            if (!seenUsers.add(normalize(approver.userId())) || !seenEmployees.add(normalize(approver.empNo()))) {
                throw new IllegalArgumentException("Each approver can appear only once.");
            }
            approvers.add(approver.userId());
        }
        var previous = getConfiguration(employeeId);
        jdbc.update("DELETE FROM ta_leave_workflow_config WHERE EMP_SEQ = ?", employeeId);
        for (int i = 0; i < approvers.size(); i++) {
            jdbc.update("INSERT INTO ta_leave_workflow_config (EMP_SEQ, STEP_NO, APPROVER_USER_ID) VALUES (?, ?, ?)",
                    employeeId, i + 1, approvers.get(i));
        }
        audit.record("LEAVE_WORKFLOW", employeeNumber, "UPDATE",
                Map.of("approverUserIds", previous), Map.of("approverUserIds", approvers), null);
        return approvers;
    }

    public String lockEmployee(int employeeId) {
        return jdbc.queryForList("SELECT EmpNo FROM ta_employee WHERE EmpSeq = ? FOR UPDATE",
                String.class, employeeId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Employee was not found."));
    }

    // The caller holds the employee lock and creates the application in the same transaction.
    public void start(TALeaveApply app, Type type) {
        List<String> approvers = getConfiguration(app.getEmpSeq());
        jdbc.update("DELETE FROM ta_leave_workflow_step WHERE LEAVE_APP_ID = ? AND WORKFLOW_TYPE = ?",
                app.getLeaveAppId(), type.name());
        for (int i = 0; i < approvers.size(); i++) {
            jdbc.update("""
                    INSERT INTO ta_leave_workflow_step
                      (LEAVE_APP_ID, WORKFLOW_TYPE, STEP_NO, APPROVER_USER_ID, STEP_STATUS)
                    VALUES (?, ?, ?, ?, ?)
                    """, app.getLeaveAppId(), type.name(), i + 1, approvers.get(i),
                    i == 0 ? "PENDING" : "WAITING");
        }
    }

    // The caller holds the application lock. True means the existing final-decision logic may run.
    public boolean decide(int applicationId, Type type, String actingUser, String action) {
        List<Step> steps = jdbc.query("""
                SELECT STEP_NO, APPROVER_USER_ID, STEP_STATUS FROM ta_leave_workflow_step
                WHERE LEAVE_APP_ID = ? AND WORKFLOW_TYPE = ? ORDER BY STEP_NO
                """, (rs, row) -> new Step(rs.getInt(1), rs.getString(2), rs.getString(3)),
                applicationId, type.name());
        if (steps.isEmpty()) return true;
        Step step = steps.stream().filter(s -> "PENDING".equals(s.status())).findFirst()
                .orElseThrow(() -> new IllegalStateException("There is no pending approval level."));
        if (!step.approver().equalsIgnoreCase(actingUser)) {
            throw new AccessDeniedException("This request is awaiting a different approver.");
        }
        String decision = switch (action) {
            case "APPROVE" -> "APPROVED";
            case "REJECT" -> "REJECTED";
            case "CANCEL" -> "CANCELLED";
            default -> throw new IllegalArgumentException("Invalid workflow decision.");
        };
        jdbc.update("""
                UPDATE ta_leave_workflow_step SET STEP_STATUS = ?, DECIDED_AT = CURRENT_TIMESTAMP(6)
                WHERE LEAVE_APP_ID = ? AND WORKFLOW_TYPE = ? AND STEP_NO = ?
                """, decision, applicationId, type.name(), step.number());
        if (!"APPROVE".equals(action)) {
            jdbc.update("""
                    UPDATE ta_leave_workflow_step SET STEP_STATUS = 'SKIPPED'
                    WHERE LEAVE_APP_ID = ? AND WORKFLOW_TYPE = ? AND STEP_STATUS = 'WAITING'
                    """, applicationId, type.name());
            return true;
        }
        return jdbc.update("""
                UPDATE ta_leave_workflow_step SET STEP_STATUS = 'PENDING'
                WHERE LEAVE_APP_ID = ? AND WORKFLOW_TYPE = ? AND STEP_NO = ? AND STEP_STATUS = 'WAITING'
                """, applicationId, type.name(), step.number() + 1) == 0;
    }

    // The caller holds the employee lock. Withdraws every unfinished step of a pending request.
    public void cancelPending(int applicationId, Type type) {
        jdbc.update("""
                UPDATE ta_leave_workflow_step SET STEP_STATUS = 'SKIPPED'
                WHERE LEAVE_APP_ID = ? AND WORKFLOW_TYPE = ? AND STEP_STATUS IN ('PENDING', 'WAITING')
                """, applicationId, type.name());
    }

    public List<TALeaveApply> assignedTo(List<TALeaveApply> pending, Type type, String userId) {
        if (pending.isEmpty()) return pending;
        Map<Integer, InboxStep> inbox = new HashMap<>();
        jdbc.query("""
                SELECT LEAVE_APP_ID, MAX(CASE WHEN STEP_STATUS = 'PENDING' THEN APPROVER_USER_ID END),
                       MAX(CASE WHEN STEP_STATUS = 'PENDING' THEN STEP_NO END), COUNT(*)
                FROM ta_leave_workflow_step WHERE WORKFLOW_TYPE = ? GROUP BY LEAVE_APP_ID
                """, rs -> {
            inbox.put(rs.getInt(1), new InboxStep(rs.getString(2), rs.getObject(3, Integer.class), rs.getInt(4)));
        }, type.name());
        return pending.stream().filter(app -> {
            InboxStep step = inbox.get(app.getLeaveAppId());
            if (step == null) return true;
            if (!userId.equalsIgnoreCase(step.approver())) return false;
            app.setWorkflowStep(step.number());
            app.setWorkflowStepCount(step.total());
            return true;
        }).toList();
    }

    private static String normalize(String value) {
        return value.toLowerCase(Locale.ROOT);
    }
}
