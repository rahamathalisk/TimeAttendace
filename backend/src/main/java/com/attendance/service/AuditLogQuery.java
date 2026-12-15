package com.attendance.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

@Service
public class AuditLogQuery {
    private static final int PAGE_SIZE = 25;
    private static final ZoneId KUWAIT = ZoneId.of("Asia/Kuwait");
    private static final String EMPLOYEE_NUMBER = """
            CASE
                WHEN a.record_type='APPROVAL_COVER' THEN a.after_values->>'$.number'
                WHEN a.record_type IN ('EMPLOYEE', 'LEAVE_WORKFLOW', 'MOBILE_REGISTRATION') THEN a.record_key
                WHEN a.record_type IN ('SHIFT', 'LEAVE_BALANCE', 'ATTENDANCE_ADJUSTMENT')
                    THEN COALESCE(a.after_values->>'$.EMPNO', a.before_values->>'$.EMPNO')
                WHEN a.record_type IN ('ATTENDANCE_OUTAGE', 'PUNCH_CORRECTION_REQUEST')
                    THEN COALESCE(NULLIF(a.after_values->>'$.employeeNumber', 'null'),
                                  NULLIF(a.before_values->>'$.employeeNumber', 'null'))
                WHEN a.record_type IN ('USER_ACCOUNT', 'USER_ROLE', 'USER_PROFILE')
                    THEN COALESCE(a.after_values->>'$.employeeNumber', a.before_values->>'$.employeeNumber',
                      (SELECT prior.after_values->>'$.employeeNumber' FROM ta_manual_audit prior
                       WHERE prior.record_type = 'USER_ACCOUNT' AND prior.record_key = a.record_key
                         AND prior.action = 'CREATE' AND prior.audit_id < a.audit_id
                       ORDER BY prior.audit_id DESC LIMIT 1),
                      (SELECT account.EmpNo FROM ta_app_reg account WHERE account.USER_ID = a.record_key
                       LIMIT 1))
            END
            """;

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;

    public AuditLogQuery(JdbcTemplate jdbc, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.mapper = mapper;
    }

    public record Entry(String id, Instant occurredAt, String actor, String employeeNo, String type, String recordKey,
                        String action, JsonNode before, JsonNode after, String reason) {}

    public record Page(List<Entry> entries, String nextBeforeId) {}

    public Page search(String employee, LocalDate from, LocalDate to, String type, String action, Long beforeId) {
        StringBuilder sql = new StringBuilder("""
                SELECT a.audit_id, a.occurred_at_utc, a.actor_user_id, a.record_type, a.record_key,
                       a.action, a.before_values, a.after_values, a.reason,
                """).append(EMPLOYEE_NUMBER).append(" AS employee_no FROM ta_manual_audit a WHERE 1=1");
        List<Object> args = new ArrayList<>();
        if (!employee.isEmpty()) {
            sql.append(" AND (").append(EMPLOYEE_NUMBER).append(") = ?");
            args.add(employee);
        }
        if (from != null) {
            sql.append(" AND a.occurred_at_utc >= ?");
            args.add(utcStart(from));
        }
        if (to != null) {
            sql.append(" AND a.occurred_at_utc < ?");
            args.add(utcStart(to.plusDays(1)));
        }
        if (!type.isEmpty()) {
            sql.append(" AND a.record_type = ?");
            args.add(type);
        }
        if (!action.isEmpty()) {
            sql.append(" AND a.action = ?");
            args.add(action);
        }
        if (beforeId != null) {
            sql.append(" AND a.audit_id < ?");
            args.add(beforeId);
        }
        sql.append(" ORDER BY a.audit_id DESC LIMIT ?");
        args.add(PAGE_SIZE + 1);
        List<Entry> entries = jdbc.query(sql.toString(), (rs, row) -> new Entry(
                rs.getString("audit_id"), rs.getObject("occurred_at_utc", LocalDateTime.class).toInstant(ZoneOffset.UTC),
                rs.getString("actor_user_id"), rs.getString("employee_no"), rs.getString("record_type"),
                rs.getString("record_key"), rs.getString("action"), readJson(rs.getString("before_values")),
                readJson(rs.getString("after_values")), rs.getString("reason")), args.toArray());
        List<Entry> page = entries.subList(0, Math.min(PAGE_SIZE, entries.size()));
        return new Page(page, entries.size() > PAGE_SIZE ? page.getLast().id() : null);
    }

    private static LocalDateTime utcStart(LocalDate date) {
        return date.atStartOfDay(KUWAIT).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
    }

    private JsonNode readJson(String value) {
        if (value == null) return null;
        try {
            return mapper.readTree(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Invalid audit record JSON.", ex);
        }
    }
}
