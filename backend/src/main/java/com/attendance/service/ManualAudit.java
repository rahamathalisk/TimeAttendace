package com.attendance.service;

import com.attendance.security.UserPrincipal;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.Map;

@Component
public class ManualAudit {
    enum RecordType {
        COMPANY("ta_company", "CompCd", "CompName, Status"),
        DEPARTMENT("ta_department", "DeptCode", "DeptName, DeptNameAr, Status"),
        LOCATION("ta_location", "LocCode", "LocDesc, LocDescA, Latitude, Longitude, Radius, Status"),
        DEPARTMENT_LOCATION("ta_deptlocation", "DeptLocSeq", "DeptCode, LocCode, Status"),
        GPS_PIN("ta_office_loc_pins", "ID", "DEPTNO, LOCATION, GATE, LATITUDE, LONGITUDE, RADIUS, STATUS"),
        PARAMETER("ta_paramtr", "CNTRYCD, RECDID, PARMCD", "LNG_DESC, SHT_DESC, LNG_DESC1, STATUS, NUMBER1, NUMBER2, NUMBER3, NUMBER4, DATE1, DATE2, DATE3, DATE4"),
        EMPLOYEE("ta_employee", "EmpNo", "EmpSeq, EmpName, ArEmpName, CntryCd, CompCode, DeptCode, LocCode, DesigCode, Gender, JrsrInd, Nationality, Doj, Dob, Email, Mobile, Status, TerminateDate, SHA2(Photo, 256) AS PhotoChecksum"),
        SHIFT("ta_shift", "ShiftId", "EMPNO, EMPSEQ, DeptCode, location, ShiftGrp, EffectiveFrom, shift1from, shift1To, Shift2From, Shift2To, graceInTime, GraceOutTime, WorkHours"),
        HOLIDAY("ta_holiday", "holiday_date", "holiday_date, holiday_name, notes"),
        LEAVE_BALANCE("ta_leave_balance", "BALANCE_ID", "EMPSEQ, EMPNO, LEAVE_TYPE_ID, LEAVE_YEAR, OPENING_BALANCE, ENTITLED_DAYS, ACCRUED_DAYS, USED_DAYS, PENDING_DAYS, EXCESS_DAYS"),
        ATTENDANCE_ADJUSTMENT("ta_time_attend_entry", "DOCNO", "EMPNO, EMPSEQ, TRNT_TYPE, TRNT_DT, TRNT_TIME, TRNT_TIME_TO, WORK_LOCATION, REMARKS, STATUS"),
        MOBILE_REGISTRATION("ta_mob_reg", "EMPNO", "EMPNO, STATUS, AUTH_TYPE, VERSION");

        private final String table;
        private final String predicate;
        private final String columns;

        RecordType(String table, String keys, String columns) {
            this.table = table;
            this.predicate = String.join(" AND ", Arrays.stream(keys.split(", ")).map(key -> key + " = ?").toList());
            this.columns = columns;
        }

        String select() {
            return "SELECT " + columns + " FROM " + table + " WHERE " + predicate + " LIMIT 1";
        }
    }

    @Value("${app.legacy-read-only:false}")
    private boolean legacyReadOnly;

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final EntityManager entityManager;

    public ManualAudit(JdbcTemplate jdbc, ObjectMapper mapper, EntityManager entityManager) {
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.entityManager = entityManager;
    }

    private String select(RecordType type) {
        return legacyReadOnly && type == RecordType.DEPARTMENT
                ? type.select().replace("DeptNameAr", "ArDeptName AS DeptNameAr")
                : type.select();
    }

    Map<String, Object> before(RecordType type, Object... keys) {
        if (Arrays.stream(keys).anyMatch(key -> key == null)) return null;
        return jdbc.queryForList(select(type) + " FOR UPDATE", keys).stream().findFirst().orElse(null);
    }

    void saved(RecordType type, Object before, Object... keys) {
        savedWithReason(type, before, null, keys);
    }

    void savedWithReason(RecordType type, Object before, String reason, Object... keys) {
        entityManager.flush();
        var after = jdbc.queryForMap(select(type), keys);
        record(type.name(), key(keys), before == null ? "CREATE" : "UPDATE", before, after, reason);
    }

    void deleted(RecordType type, Object before, Object... keys) {
        if (before != null) record(type.name(), key(keys), "DELETE", before, null, null);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void record(String type, String key, String action, Object before, Object after, String reason) {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        String actor = authentication != null && authentication.getPrincipal() instanceof UserPrincipal user
                ? user.getUserId() : "SYSTEM";
        recordAs(actor, type, key, action, before, after, reason);
    }

    void recordAs(String actor, String type, String key, String action, Object before, Object after, String reason) {
        jdbc.update("""
                INSERT INTO ta_manual_audit
                    (actor_user_id, record_type, record_key, action, before_values, after_values, reason)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, actor, type, key, action, json(before), json(after),
                reason == null ? null : reason.substring(0, Math.min(reason.length(), 500)));
    }

    private static String key(Object[] values) {
        return String.join(":", Arrays.stream(values).map(String::valueOf).toList());
    }

    private String json(Object value) {
        if (value == null) return null;
        try {
            return mapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to record the change in the audit trail.", ex);
        }
    }
}
