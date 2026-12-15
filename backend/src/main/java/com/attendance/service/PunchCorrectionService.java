package com.attendance.service;

import com.attendance.entity.TAEmployee;
import com.attendance.repository.TAEmployeeRepository;
import com.attendance.security.UserPrincipal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
public class PunchCorrectionService {
    private static final ZoneId KUWAIT = ZoneId.of("Asia/Kuwait");
    private static final String SELECT = """
            SELECT r.*, e.EmpNo, e.EmpName, e.DeptCode
            FROM ta_punch_correction_request r INNER JOIN ta_employee e ON e.EmpSeq = r.employee_id
            """;

    public enum Direction { IN, OUT }
    public record Draft(LocalDate date, LocalTime time, Direction direction, String reason) {}
    public record Decision(Boolean approve, String note) {}
    public record Request(long id, int employeeId, String employeeNumber, String employeeName, Integer department,
                          LocalDate date, LocalTime time, Direction direction, String reason, String status,
                          Instant submittedAt, String decidedBy, Instant decidedAt, String decisionNote,
                          Integer adjustmentDocNo) {}

    @Value("${app.legacy-read-only:false}")
    private boolean legacyReadOnly;

    private final JdbcClient jdbc;
    private final TAEmployeeRepository employees;
    private final AttendanceService attendance;
    private final ManualAudit audit;

    public PunchCorrectionService(JdbcClient jdbc, TAEmployeeRepository employees, AttendanceService attendance, ManualAudit audit) {
        this.jdbc = jdbc;
        this.employees = employees;
        this.attendance = attendance;
        this.audit = audit;
    }

    public List<Request> mine(UserPrincipal principal) {
        return query(jdbc.sql(SELECT + " WHERE e.EmpNo = :employee ORDER BY r.request_id DESC")
                .param("employee", principal.getEmpNo(), java.sql.Types.VARCHAR)).list();
    }

    List<Request> pendingForSignoff(LocalDate from, LocalDate to) {
        return query(jdbc.sql(SELECT + " WHERE r.request_status='PENDING' AND r.punch_date BETWEEN :from AND :to ORDER BY r.request_id")
                .param("from",from).param("to",to)).list();
    }

    public List<Request> queue(UserPrincipal reviewer) {
        requireReviewer(reviewer);
        String filter = reviewer.isAdminRole() ? "" : " AND e.DeptCode = :department";
        var statement = jdbc.sql(SELECT + " WHERE r.request_status = 'PENDING' AND NOT (e.EmpNo <=> :own)"
                + filter + " ORDER BY r.request_id").param("own", reviewer.getEmpNo(), java.sql.Types.VARCHAR);
        if (!reviewer.isAdminRole()) statement.param("department", reviewerDepartment(reviewer));
        return query(statement).list();
    }

    @Transactional
    public Request submit(UserPrincipal principal, Draft draft) {
        TAEmployee employee = linkedEmployee(principal);
        if (!"A".equalsIgnoreCase(employee.getStatus())) throw new AccessDeniedException("An active employee record is required.");
        String reason = note(draft.reason());
        if (draft.date() == null || draft.date().getYear() < 1000 || draft.time() == null || draft.direction() == null
                || draft.time().getSecond() != 0 || draft.time().getNano() != 0
                || draft.date().atTime(draft.time()).isAfter(LocalDateTime.now(KUWAIT)) || reason == null) {
            throw new IllegalArgumentException("Enter a past or current punch date and time, a direction, and a reason.");
        }
        if ((employee.getDoj() != null && draft.date().isBefore(HolidayService.calendarDate(employee.getDoj())))
                || (employee.getTerminateDate() != null && draft.date().isAfter(HolidayService.calendarDate(employee.getTerminateDate())))) {
            throw new IllegalArgumentException("The punch date must be within your employment dates.");
        }
        ensureMissing(employee.getEmpSeq(), draft.date(), draft.time(), draft.direction());
        var key = new GeneratedKeyHolder();
        try {
            jdbc.sql("""
                    INSERT INTO ta_punch_correction_request (employee_id, punch_date, punch_time, direction, reason, submitted_by)
                    VALUES (:employee, :date, :time, :direction, :reason, :user)
                    """).param("employee", employee.getEmpSeq()).param("date", draft.date()).param("time", draft.time())
                    .param("direction", draft.direction().name()).param("reason", reason).param("user", principal.getUserId()).update(key);
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("A pending or approved request already exists for this punch.");
        }
        Request saved = find(key.getKey().longValue(), false);
        audit.record("PUNCH_CORRECTION_REQUEST", Long.toString(saved.id()), "SUBMIT", null, saved, reason);
        return saved;
    }

    @Transactional
    public Request decide(UserPrincipal reviewer, long id, Decision decision) {
        requireReviewer(reviewer);
        Request before = find(id, true);
        if (before.employeeNumber().equalsIgnoreCase(reviewer.getEmpNo())
                || (!reviewer.isAdminRole() && !Objects.equals(before.department(), reviewerDepartment(reviewer)))) {
            throw new AccessDeniedException("You cannot review this punch correction request.");
        }
        if (!"PENDING".equals(before.status())) throw new IllegalArgumentException("This request has already been reviewed.");
        String note = note(decision.note());
        if (decision.approve() == null || (!decision.approve() && note == null)) {
            throw new IllegalArgumentException("Select a decision and enter a reason when rejecting.");
        }
        Integer docNo = null;
        if (decision.approve()) {
            ensureMissing(before.employeeId(), before.date(), before.time(), before.direction());
        }
        if (decision.approve() && !legacyReadOnly) {
            String actor = reviewer.getUserId();
            docNo = attendance.saveManualAdjustment(Map.of(
                    "empNo", before.employeeNumber(), "entryDate", before.date().toString(),
                    "entryTime", before.time().toString(), "entryType", before.direction().name(),
                    "reason", before.reason(), "workLocation", ""
            ), actor.substring(0, Math.min(actor.length(), 15))).getDocNo();
        }
        String status = decision.approve() ? "APPROVED" : "REJECTED";
        jdbc.sql("""
                UPDATE ta_punch_correction_request SET request_status = :status, decided_by = :reviewer,
                    decided_at_utc = UTC_TIMESTAMP(6), decision_note = :note, adjustment_doc_no = :doc
                WHERE request_id = :id
                """).param("status", status).param("reviewer", reviewer.getUserId())
                .param("note", note, java.sql.Types.VARCHAR).param("doc", docNo, java.sql.Types.INTEGER).param("id", id).update();
        Request saved = find(id, false);
        audit.record("PUNCH_CORRECTION_REQUEST", Long.toString(id), decision.approve() ? "APPROVE" : "REJECT",
                before, saved, note);
        return saved;
    }

    private void ensureMissing(int employee, LocalDate date, LocalTime time, Direction direction) {
        int kind = direction == Direction.IN ? 1 : 2;
        boolean exists = jdbc.sql("""
                SELECT EXISTS(
                    SELECT 1 FROM ta_time_attend_data
                    WHERE EMPSEQ = :employee AND TRNT_DT = :date AND TRNT_TIME = :time AND TRNT_TYPE = :kind
                      AND (TASTATUS IS NULL OR TASTATUS <> 'D')
                    UNION ALL
                    SELECT 1 FROM ta_time_attend_entry
                    WHERE EMPSEQ = :employee AND TRNT_DT = :date AND TRNT_TIME = :time AND TRNT_TYPE = :entryKind AND STATUS = 'A'
                )
                """).param("employee", employee).param("date", date).param("time", date.atTime(time))
                .param("kind", kind).param("entryKind", Integer.toString(kind)).query(Boolean.class).single();
        if (exists) throw new IllegalArgumentException("An active punch already exists at this time.");
    }

    private static String note(String value) {
        if (value == null || value.isBlank()) return null;
        String clean = value.strip();
        if (clean.length() > 500) throw new IllegalArgumentException("Enter a reason up to 500 characters.");
        return clean;
    }

    private static void requireReviewer(UserPrincipal principal) {
        if (principal.isEmployeeScoped()) throw new AccessDeniedException("Manager or administrator access is required.");
    }

    private TAEmployee linkedEmployee(UserPrincipal user) {
        return (user.getEmpNo() == null ? java.util.Optional.<TAEmployee>empty() : employees.findByEmpNo(user.getEmpNo()))
                .orElseThrow(() -> new AccessDeniedException("An active employee record is required."));
    }

    Integer reviewerDepartment(UserPrincipal reviewer) {
        requireReviewer(reviewer);
        if (reviewer.isAdminRole()) return null;
        TAEmployee manager = linkedEmployee(reviewer);
        if (manager.getDeptCode() == null || !"A".equalsIgnoreCase(manager.getStatus())) {
            throw new AccessDeniedException("An active employee record with a department is required.");
        }
        return manager.getDeptCode();
    }

    private Request find(long id, boolean lock) {
        return query(jdbc.sql(SELECT + " WHERE r.request_id = :id" + (lock ? " FOR UPDATE OF r" : "")).param("id", id))
                .optional().orElseThrow(() -> new IllegalArgumentException("Punch correction request was not found."));
    }

    private static JdbcClient.MappedQuerySpec<Request> query(JdbcClient.StatementSpec statement) {
        return statement.query((row, index) -> {
            LocalDateTime decided = row.getObject("decided_at_utc", LocalDateTime.class);
            return new Request(row.getLong("request_id"), row.getInt("employee_id"), row.getString("EmpNo"),
                    row.getString("EmpName"), row.getObject("DeptCode", Integer.class),
                    row.getObject("punch_date", LocalDate.class), row.getObject("punch_time", LocalTime.class),
                    Direction.valueOf(row.getString("direction")), row.getString("reason"),
                    row.getTimestamp("reversed_at_utc") == null ? row.getString("request_status") : "REVERSED",
                    row.getObject("submitted_at_utc", LocalDateTime.class).toInstant(ZoneOffset.UTC),
                    row.getString("decided_by"), decided == null ? null : decided.toInstant(ZoneOffset.UTC),
                    row.getString("decision_note"), row.getObject("adjustment_doc_no", Integer.class));
        });
    }
}
