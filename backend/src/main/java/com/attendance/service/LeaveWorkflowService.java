package com.attendance.service;

import com.attendance.entity.TALeaveApply;
import com.attendance.security.UserPrincipal;
import org.springframework.beans.factory.annotation.Value;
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
                                      String status, LocalDateTime decidedAt, String comments) {}
    private record DecisionLog(String userId, String name, String action, LocalDateTime date, String comments) {}
    private record AssignedApproval(String approverId, RequestApprovalStep step) {}
    private record Step(int number, String approver, String status) {}
    private record InboxStep(String approver, Integer number, int total, LocalDateTime since, boolean reminded) {}

    private final JdbcTemplate jdbc;
    private final ManualAudit audit;

    @Value("${app.legacy-read-only:false}")
    private boolean legacyReadOnly;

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

    public List<RequestApprovalStep> getRequestApprovalChain(TALeaveApply app, Type type, UserPrincipal user) {
        boolean owner = app.getEmpNo().equalsIgnoreCase(user.getEmpNo());
        if (user.isEmployeeScoped() && !owner) {
            throw new AccessDeniedException("Access denied to this approval chain.");
        }
        List<AssignedApproval> steps = jdbc.query("""
                SELECT w.STEP_NO, w.APPROVER_USER_ID, r.EMPNO, w.STEP_STATUS, w.DECIDED_AT,
                       COALESCE(NULLIF(e.EmpName, ''), NULLIF(r.NAME, ''), w.APPROVER_USER_ID) AS approver_name,
                       e.ArEmpName
                FROM %s w
                LEFT JOIN ta_app_reg r ON r.USER_ID = w.APPROVER_USER_ID
                LEFT JOIN ta_employee e ON e.EmpNo = r.EMPNO
                WHERE w.LEAVE_APP_ID = ? AND w.WORKFLOW_TYPE = ?
                ORDER BY w.STEP_NO
                """.formatted(ApprovalCover.ROUTES), (row, index) -> new AssignedApproval(row.getString("APPROVER_USER_ID"),
                new RequestApprovalStep(row.getInt("STEP_NO"), row.getString("EMPNO"),
                        row.getString("approver_name"), row.getString("ArEmpName"),
                        row.getString("STEP_STATUS"), row.getObject("DECIDED_AT", LocalDateTime.class), null)),
                app.getLeaveAppId(), type.name());
        if (!owner && !user.isAdminRole() && !steps.isEmpty()
                && steps.stream().noneMatch(step -> step.approverId().equalsIgnoreCase(user.getUsername()))) {
            throw new AccessDeniedException("Access denied to this approval chain.");
        }
        String prefix = type == Type.RESUMPTION ? "RESUMPTION_" : "";
        String approved = prefix + "APPROVE";
        String rejected = prefix + "REJECT";
        String intermediate = type == Type.RESUMPTION ? "RESUMPTION_STEP" : "STEP_APPROVE";
        List<DecisionLog> logs = jdbc.query("""
                SELECT ACTION_BY, ACTION_BY_NAME, ACTION_TYPE, ACTION_DATE, COMMENTS
                FROM ta_leave_action_log
                WHERE LEAVE_APP_ID = ? AND ACTION_TYPE IN (?, ?, ?)
                ORDER BY ACTION_ID DESC
                """, (row, index) -> new DecisionLog(row.getString(1), row.getString(2),
                row.getString(3), row.getObject(4, LocalDateTime.class), row.getString(5)),
                app.getLeaveAppId(), approved, rejected, intermediate);
        if (steps.isEmpty()) {
            String status = type == Type.RESUMPTION ? app.getResumptionStatus() : app.getApprovalStatus();
            if (type == Type.LEAVE && "RESUMED".equals(status)) status = "APPROVED";
            if (!"APPROVED".equals(status) && !"REJECTED".equals(status)) return List.of();
            String decisionStatus = status;
            String action = "APPROVED".equals(status) ? approved : rejected;
            return logs.stream().filter(log -> action.equals(log.action())).findFirst()
                    .map(log -> List.of(new RequestApprovalStep(1, null, log.name(), null,
                            decisionStatus, log.date(), decisionComment(log)))).orElseGet(List::of);
        }
        return steps.stream().map(assigned -> {
            RequestApprovalStep step = assigned.step();
            String comments = logs.stream().filter(log -> assigned.approverId().equalsIgnoreCase(log.userId())
                    && (("APPROVED".equals(step.status()) && (approved.equals(log.action()) || intermediate.equals(log.action())))
                    || ("REJECTED".equals(step.status()) && rejected.equals(log.action()))))
                    .findFirst().map(LeaveWorkflowService::decisionComment).orElse(null);
            return new RequestApprovalStep(step.level(), step.empNo(), step.name(), step.nameAr(), step.status(),
                    step.decidedAt(), comments);
        }).toList();
    }

    private static String decisionComment(DecisionLog log) {
        String text = log.comments();
        if (text == null || text.isBlank()) return null;
        String verb = log.action().endsWith("REJECT") ? "REJECT" : "APPROVE";
        String legacyPrefix = verb + " resumption by " + log.name();
        if (text.startsWith(legacyPrefix + " - ")) text = text.substring(legacyPrefix.length() + 3);
        if (List.of("Approved by Manager", "Approved by manager", "Rejected by Manager",
                "Resumption approved by supervisor", "Resumption rejected by supervisor",
                "Approved and forwarded to the next level.", legacyPrefix, verb + " by " + log.name()).contains(text)) return null;
        return text;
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
        if (legacyReadOnly) {
            jdbc.update("""
                    INSERT INTO ta_portal_leave_lock (EMP_SEQ)
                    SELECT EmpSeq FROM ta_employee WHERE EmpSeq = ?
                    ON DUPLICATE KEY UPDATE EMP_SEQ = ta_portal_leave_lock.EMP_SEQ
                    """, employeeId);
        }
        String query = "SELECT EmpNo FROM ta_employee WHERE EmpSeq = ?";
        if (!legacyReadOnly) {
            query += " FOR UPDATE";
        }
        return jdbc.queryForList(query,
                String.class, employeeId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Employee was not found."));
    }

    // The caller holds the employee lock and creates the application in the same transaction.
    public void start(TALeaveApply app, Type type) {
        List<String> approvers = getConfiguration(app.getEmpSeq());
        // Re-submitting a resumption must invalidate any forms opened for the previous attempt.
        jdbc.update("""
                UPDATE ta_approval_cover SET substitute=NULL,valid_from=NULL,valid_to=NULL,assigned_at=NULL,
                    reminded_at=NULL,decision_by=NULL,revision=revision+1 WHERE leave_app_id=? AND workflow_type=?
                """,app.getLeaveAppId(),type.name());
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
        if (!approvers.isEmpty()) activate(app.getLeaveAppId(), type, 1);
    }

    private void activate(int id, Type type, int level) {
        jdbc.update("""
                INSERT INTO ta_approval_cover(leave_app_id,workflow_type,step_no,assigned_at,revision)
                VALUES (?,?,?,UTC_TIMESTAMP(6)+INTERVAL 3 HOUR,1)
                ON DUPLICATE KEY UPDATE assigned_at=UTC_TIMESTAMP(6)+INTERVAL 3 HOUR
                """, id,type.name(),level);
    }

    // The caller holds the application lock. True means the existing final-decision logic may run.
    public boolean decide(TALeaveApply app, Type type, UserPrincipal reviewer, String action) {
        int applicationId = app.getLeaveAppId();
        String actingUser = reviewer.getUsername();
        if (app.getEmpNo().equalsIgnoreCase(reviewer.getEmpNo())) {
            throw new AccessDeniedException("You cannot review your own leave or resumption.");
        }
        List<Step> steps = jdbc.query("""
                SELECT STEP_NO, APPROVER_USER_ID, STEP_STATUS FROM %s route
                WHERE LEAVE_APP_ID = ? AND WORKFLOW_TYPE = ? ORDER BY STEP_NO
                """.formatted(ApprovalCover.ROUTES), (rs, row) -> new Step(rs.getInt(1), rs.getString(2), rs.getString(3)),
                applicationId, type.name());
        if (steps.isEmpty()) {
            if (!reviewer.isAdminRole()) throw new AccessDeniedException("Unassigned requests require an administrator.");
            return true;
        }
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
        jdbc.update("""
                UPDATE ta_approval_cover SET decision_by=? WHERE leave_app_id=? AND workflow_type=? AND step_no=?
                """, actingUser, applicationId, type.name(), step.number());
        if (!"APPROVE".equals(action)) {
            jdbc.update("""
                    UPDATE ta_leave_workflow_step SET STEP_STATUS = 'SKIPPED'
                    WHERE LEAVE_APP_ID = ? AND WORKFLOW_TYPE = ? AND STEP_STATUS = 'WAITING'
                    """, applicationId, type.name());
            return true;
        }
        boolean complete = jdbc.update("""
                UPDATE ta_leave_workflow_step SET STEP_STATUS = 'PENDING'
                WHERE LEAVE_APP_ID = ? AND WORKFLOW_TYPE = ? AND STEP_NO = ? AND STEP_STATUS = 'WAITING'
                """, applicationId, type.name(), step.number() + 1) == 0;
        if (!complete) activate(applicationId,type,step.number()+1);
        return complete;
    }

    // The caller holds the employee lock. Withdraws every unfinished step of a pending request.
    public void cancelPending(int applicationId, Type type) {
        jdbc.update("""
                UPDATE ta_leave_workflow_step SET STEP_STATUS = 'SKIPPED'
                WHERE LEAVE_APP_ID = ? AND WORKFLOW_TYPE = ? AND STEP_STATUS IN ('PENDING', 'WAITING')
                """, applicationId, type.name());
    }

    public List<TALeaveApply> assignedTo(List<TALeaveApply> pending, Type type, UserPrincipal reviewer) {
        if (pending.isEmpty()) return pending;
        Map<Integer, InboxStep> inbox = new HashMap<>();
        jdbc.query("""
                SELECT LEAVE_APP_ID, MAX(CASE WHEN STEP_STATUS = 'PENDING' THEN APPROVER_USER_ID END),
                       MAX(CASE WHEN STEP_STATUS = 'PENDING' THEN STEP_NO END), COUNT(*),
                       MAX(CASE WHEN STEP_STATUS='PENDING' THEN waiting_since END),
                       MAX(CASE WHEN STEP_STATUS='PENDING' THEN reminded_at END)
                FROM %s route WHERE WORKFLOW_TYPE = ? GROUP BY LEAVE_APP_ID
                """.formatted(ApprovalCover.ROUTES), rs -> {
            inbox.put(rs.getInt(1), new InboxStep(rs.getString(2), rs.getObject(3, Integer.class), rs.getInt(4),
                    rs.getObject(5,LocalDateTime.class),rs.getObject(6)!=null));
        }, type.name());
        return pending.stream().filter(app -> {
            InboxStep step = inbox.get(app.getLeaveAppId());
            if (app.getEmpNo().equalsIgnoreCase(reviewer.getEmpNo())) return false;
            if (step == null) return reviewer.isAdminRole();
            if (!reviewer.getUsername().equalsIgnoreCase(step.approver())) return false;
            app.setApprovalOverdue(ApprovalCover.overdue(step.since(),LocalDateTime.now(ApprovalCover.KUWAIT)));
            app.setApprovalReminder(step.reminded());
            app.setWorkflowStep(step.number());
            app.setWorkflowStepCount(step.total());
            return true;
        }).toList();
    }

    private static String normalize(String value) {
        return value.toLowerCase(Locale.ROOT);
    }
}
