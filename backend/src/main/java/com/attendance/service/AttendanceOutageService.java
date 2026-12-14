package com.attendance.service;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

@Service
public class AttendanceOutageService {
    private static final ZoneId KUWAIT = ZoneId.of("Asia/Kuwait");
    private static final String SELECT = """
            SELECT o.outage_id, o.outage_date, o.employee_id, e.EmpNo, e.EmpName, o.outage_type, o.remarks
            FROM ta_attendance_outage o LEFT JOIN ta_employee e ON e.EmpSeq = o.employee_id
            """;

    public enum Cause {
        NETWORK("Network outage"), APPLICATION("Application outage"),
        DEVICE("Punch device outage"), OTHER("Other outage");

        private final String label;

        Cause(String label) { this.label = label; }

        public String label() { return label; }
    }

    public enum Scope { ALL, EMPLOYEE }

    public record Draft(LocalDate date, Scope scope, Integer employeeId, Cause cause, String remarks) {}
    public record Outage(long id, LocalDate date, Integer employeeId, String employeeNumber,
                         String employeeName, Cause cause, String remarks) {}

    private final JdbcClient jdbc;
    private final ManualAudit audit;

    public AttendanceOutageService(JdbcClient jdbc, ManualAudit audit) {
        this.jdbc = jdbc;
        this.audit = audit;
    }

    public List<Outage> list() {
        return query(jdbc.sql(SELECT + " ORDER BY o.outage_date DESC, o.outage_id DESC")).list();
    }

    List<Outage> forReport(LocalDate from, LocalDate to, List<Integer> employees) {
        return query(jdbc.sql(SELECT + """
                 WHERE o.outage_date BETWEEN :from AND :to
                   AND (o.employee_id IS NULL OR o.employee_id IN (:employees))
                """).param("from", from).param("to", to).param("employees", employees)).list();
    }

    @Transactional
    public Outage save(Long id, Draft draft) {
        String remarks = draft.remarks() == null ? "" : draft.remarks().strip();
        if (draft.date() == null || draft.date().getYear() < 1000 || draft.date().isAfter(LocalDate.now(KUWAIT))) {
            throw new IllegalArgumentException("Enter an outage date on or before today.");
        }
        if (draft.cause() == null || remarks.isEmpty() || remarks.length() > 240) {
            throw new IllegalArgumentException("Choose an outage cause and enter remarks up to 240 characters.");
        }
        if (draft.scope() == null || (draft.scope() == Scope.ALL) != (draft.employeeId() == null)) {
            throw new IllegalArgumentException("Choose all employees or select one employee.");
        }
        Outage before = id == null ? null : find(id, true);
        if (draft.employeeId() != null && jdbc.sql("SELECT 1 FROM ta_employee WHERE EmpSeq = :employee")
                .param("employee", draft.employeeId()).query(Integer.class).optional().isEmpty()) {
            throw new IllegalArgumentException("Choose an existing employee.");
        }
        long savedId;
        try {
            if (id == null) {
                var key = new GeneratedKeyHolder();
                bind(jdbc.sql("""
                        INSERT INTO ta_attendance_outage (outage_date, employee_id, outage_type, remarks)
                        VALUES (:date, :employee, :cause, :remarks)
                        """), draft, remarks).update(key);
                savedId = key.getKey().longValue();
            } else {
                bind(jdbc.sql("""
                        UPDATE ta_attendance_outage
                        SET outage_date = :date, employee_id = :employee, outage_type = :cause, remarks = :remarks
                        WHERE outage_id = :id
                        """), draft, remarks).param("id", id).update();
                savedId = id;
            }
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("An outage already exists for this date and scope.");
        }
        Outage saved = find(savedId, false);
        audit.record("ATTENDANCE_OUTAGE", Long.toString(savedId),
                before == null ? "CREATE" : "UPDATE", before, saved, remarks);
        return saved;
    }

    @Transactional
    public void remove(long id) {
        Outage before = find(id, true);
        jdbc.sql("DELETE FROM ta_attendance_outage WHERE outage_id = :id").param("id", id).update();
        audit.record("ATTENDANCE_OUTAGE", Long.toString(id), "DELETE", before, null, before.remarks());
    }

    private Outage find(long id, boolean lock) {
        return query(jdbc.sql(SELECT + " WHERE o.outage_id = :id" + (lock ? " FOR UPDATE OF o" : "")).param("id", id))
                .optional().orElseThrow(() -> new IllegalArgumentException("This outage no longer exists. Reload the list."));
    }

    private static JdbcClient.StatementSpec bind(JdbcClient.StatementSpec query, Draft draft, String remarks) {
        return query.param("date", draft.date()).param("employee", draft.employeeId(), java.sql.Types.INTEGER)
                .param("cause", draft.cause().name()).param("remarks", remarks);
    }

    private static JdbcClient.MappedQuerySpec<Outage> query(JdbcClient.StatementSpec sql) {
        return sql.query((rs, row) -> new Outage(rs.getLong(1), rs.getObject(2, LocalDate.class),
                rs.getObject(3, Integer.class), rs.getString(4), rs.getString(5),
                Cause.valueOf(rs.getString(6)), rs.getString(7)));
    }
}
