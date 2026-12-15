package com.attendance.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.util.*;

@Service
public class ApprovalCover {
    private final JdbcTemplate jdbc;
    private final LeaveWorkflowService workflow;
    private final ManualAudit audit;
    static final ZoneId KUWAIT = ZoneId.of("Asia/Kuwait");

    public ApprovalCover(JdbcTemplate jdbc, LeaveWorkflowService workflow, ManualAudit audit) {
        this.jdbc = jdbc;
        this.workflow = workflow;
        this.audit = audit;
    }

    // One person may only review one level of a given workflow, including as a substitute.
    private static final String REVIEWERS = """
        (SELECT w.LEAVE_APP_ID, w.WORKFLOW_TYPE, u.EmpNo FROM ta_leave_workflow_step w
         JOIN ta_app_reg u ON u.USER_ID=w.APPROVER_USER_ID
         UNION ALL
         SELECT c.leave_app_id, c.workflow_type, u.EmpNo FROM ta_approval_cover c
         JOIN ta_app_reg u ON u.USER_ID=c.decision_by)
        """;

    // Keep the original hierarchy intact. Every inbox, decision and chain uses the same routing rule.
    static final String ROUTES = """
        (SELECT w.LEAVE_APP_ID, w.WORKFLOW_TYPE, w.STEP_NO, w.STEP_STATUS, w.DECIDED_AT,
                w.APPROVER_USER_ID AS original_user, c.substitute, c.valid_from, c.valid_to,
                COALESCE(c.revision,0) AS revision, c.reminded_at, c.assigned_at,
                CASE WHEN w.STEP_STATUS <> 'PENDING' THEN COALESCE(c.decision_by,w.APPROVER_USER_ID)
                     WHEN DATE(UTC_TIMESTAMP()+INTERVAL 3 HOUR) BETWEEN c.valid_from AND c.valid_to
                       AND e.EmpSeq IS NOT NULL AND e.EmpSeq <> a.EMPSEQ
                       AND NOT EXISTS (
                         SELECT 1 FROM %s other
                         WHERE other.LEAVE_APP_ID=w.LEAVE_APP_ID AND other.WORKFLOW_TYPE=w.WORKFLOW_TYPE
                           AND other.EmpNo=e.EmpNo)
                       THEN c.substitute ELSE w.APPROVER_USER_ID END AS APPROVER_USER_ID,
                COALESCE(c.assigned_at, IF(w.WORKFLOW_TYPE='RESUMPTION',a.UPD_DT,NULL),a.CRE_DT) AS waiting_since
         FROM ta_leave_workflow_step w
         JOIN ta_leave_apply a ON a.LEAVE_APP_ID=w.LEAVE_APP_ID
         LEFT JOIN ta_approval_cover c ON c.leave_app_id=w.LEAVE_APP_ID AND c.workflow_type=w.WORKFLOW_TYPE AND c.step_no=w.STEP_NO
         LEFT JOIN ta_app_reg r ON r.USER_ID=c.substitute AND r.STATUS='A' AND r.USER_ROLE IN (2,3)
         LEFT JOIN ta_employee e ON e.EmpNo=r.EmpNo AND e.Status='A')
        """.formatted(REVIEWERS);

    public record Task(int id, String type, int level, int document, String employee, String number,
                       String original, String responsible, String substitute, LocalDate from, LocalDate to,
                       LocalDateTime since, LocalDateTime reminded, int revision, boolean overdue, List<String> excluded) {}
    public record Change(int id, String type, int level, int revision, String action, String substitute,
                         LocalDate from, LocalDate to, String reason) {}

    public List<Task> tasks() {
        return jdbc.query("""
                 SELECT t.*, a.DOCNO, a.EMPNO, emp.EmpName,
                   (SELECT GROUP_CONCAT(DISTINCT other.EmpNo ORDER BY other.EmpNo)
                    FROM %s other WHERE other.LEAVE_APP_ID=t.LEAVE_APP_ID
                    AND other.WORKFLOW_TYPE=t.WORKFLOW_TYPE) AS excluded
                 FROM %s
                 t JOIN ta_leave_apply a ON a.LEAVE_APP_ID=t.LEAVE_APP_ID
                 JOIN ta_employee emp ON emp.EmpSeq=a.EMPSEQ
                 WHERE t.STEP_STATUS='PENDING' AND a.STATUS='A'
                 AND IF(t.WORKFLOW_TYPE='LEAVE',a.APPROVAL_STATUS,a.RESUMPTION_STATUS)='PENDING'
                 ORDER BY t.waiting_since, t.LEAVE_APP_ID
                """.formatted(REVIEWERS, ROUTES), (r,i) -> new Task(r.getInt("LEAVE_APP_ID"),r.getString("WORKFLOW_TYPE"),
                r.getInt("STEP_NO"),r.getInt("DOCNO"),r.getString("EmpName"),r.getString("EMPNO"),
                r.getString("original_user"),r.getString("APPROVER_USER_ID"),r.getString("substitute"),
                r.getObject("valid_from",LocalDate.class),r.getObject("valid_to",LocalDate.class),
                r.getObject("waiting_since",LocalDateTime.class),r.getObject("reminded_at",LocalDateTime.class),
                r.getInt("revision"),overdue(r.getObject("waiting_since",LocalDateTime.class), LocalDateTime.now(KUWAIT)),
                Arrays.asList(Objects.toString(r.getString("excluded"),"").split(","))));
    }

    static boolean overdue(LocalDateTime since, LocalDateTime now) {
        return since != null && !since.plusHours(24).isAfter(now);
    }

    static void checkDates(LocalDate from, LocalDate to, LocalDate today) {
        if (from == null || to == null || from.isBefore(today) || to.isBefore(from))
            throw new IllegalArgumentException("Select a valid period starting today or later.");
    }

    private Task current(Change change) {
        return tasks().stream().filter(task -> task.id()==change.id() && task.type().equals(change.type())
                && task.level()==change.level()).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("This approval is no longer pending."));
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    public Task change(Change change) {
        if (jdbc.queryForList("SELECT LEAVE_APP_ID FROM ta_leave_apply WHERE LEAVE_APP_ID=? FOR UPDATE",
                change.id()).isEmpty()) throw new IllegalArgumentException("Request not found.");
        Task before = current(change);
        if (before.revision()!=change.revision()) throw new IllegalArgumentException("Refresh the approval list.");
        String reason = Objects.toString(change.reason(),"").trim();
        if (reason.length()>500 || (!"REMIND".equals(change.action()) && reason.isEmpty()))
            throw new IllegalArgumentException("Enter a reason of up to 500 characters.");
        String substitute = null;
        LocalDate from = null, to = null;
        boolean reminder = "REMIND".equals(change.action());
        if ("ASSIGN".equals(change.action())) {
            checkDates(change.from(),change.to(),LocalDate.now(KUWAIT));
            var candidate = workflow.getApprovers().stream().filter(a -> a.userId().equals(change.substitute())).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("Choose an active substitute."));
            if (candidate.empNo().equalsIgnoreCase(before.number()) || Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM %s reviewer
                WHERE reviewer.LEAVE_APP_ID=? AND reviewer.WORKFLOW_TYPE=? AND reviewer.EmpNo=?)
                """.formatted(REVIEWERS),Boolean.class,change.id(),change.type(),candidate.empNo())))
                throw new IllegalArgumentException("Choose someone outside this request and its approval chain.");
            substitute = candidate.userId();
            from = change.from();
            to = change.to();
        } else if (!reminder && (!"REVOKE".equals(change.action()) || before.substitute()==null)) {
            throw new IllegalArgumentException("Invalid approval action.");
        }
        jdbc.update("""
                INSERT IGNORE INTO ta_approval_cover(leave_app_id,workflow_type,step_no) VALUES (?,?,?)
                """,change.id(),change.type(),change.level());
        if (reminder) {
            jdbc.update("""
                    UPDATE ta_approval_cover SET reminded_at=UTC_TIMESTAMP(6)+INTERVAL 3 HOUR, revision=revision+1
                    WHERE leave_app_id=? AND workflow_type=? AND step_no=?
                    """,change.id(),change.type(),change.level());
        } else {
            jdbc.update("""
                    UPDATE ta_approval_cover SET substitute=?,valid_from=?,valid_to=?,reminded_at=NULL,revision=revision+1
                    WHERE leave_app_id=? AND workflow_type=? AND step_no=?
                    """,substitute,from,to,change.id(),change.type(),change.level());
        }
        var after = current(change);
        audit.record("APPROVAL_COVER",before.number()+":"+before.id()+":"+before.type()+":"+before.level(),
                change.action(), before, after,reason);
        return after;
    }
}
