package com.attendance.service;

import com.attendance.security.UserPrincipal;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.*;
import java.time.*;
import java.util.*;

@Service
public class MonthSignoff {
    private final JdbcTemplate jdbc;
    private final LiveAttendanceReport reports;
    private final PunchCorrectionService corrections;
    private final ReportService exports;
    private final ManualAudit audit;
    private final ObjectMapper mapper;

    public MonthSignoff(JdbcTemplate jdbc, LiveAttendanceReport reports, PunchCorrectionService corrections,
                        ReportService exports, ManualAudit audit, ObjectMapper mapper) {
        this.jdbc=jdbc;
        this.reports=reports;
        this.corrections=corrections;
        this.exports=exports;
        this.audit=audit;
        this.mapper=mapper;
    }

    public record Signature(String state, String hash, String reference, String reviewer, LocalDateTime at, String reason, int revision) {}
    public record Summary(String month, boolean complete, int employees, LiveAttendanceReport.Totals totals,
                          List<AttendanceExceptions.Entry> exceptions, int pending, String hash, Signature signature,
                          boolean changed) {}
    public record Decision(String month, String hash, int revision, boolean reviewed, String reason, String action) {}
    private record Analysis(Summary summary, LiveAttendanceReport.Report report) {}
    public record Download(String name, byte[] bytes) {}

    private Signature signature(String month, boolean lock) {
        return jdbc.query("SELECT * FROM ta_month_review WHERE report_month=?"+(lock?" FOR UPDATE":""),
                (r,i) -> new Signature(r.getString("review_state"),r.getString("report_hash"),r.getString("export_ref"),
                        r.getString("reviewer"),r.getObject("reviewed_at",LocalDateTime.class),r.getString("reason"),
                        r.getInt("revision")),month).stream().findFirst().orElse(null);
    }

    static String digest(ObjectMapper mapper, Object value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(mapper.writeValueAsBytes(value)));
        } catch (NoSuchAlgorithmException | JsonProcessingException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private Analysis analyze(String period, boolean lock) {
        YearMonth month = AccrualMonitor.period(period);
        var saved = signature(period,lock);
        var live = reports.generate(LiveAttendanceReport.Type.DETAIL,null,null,null,null,
                java.sql.Date.valueOf(month.atDay(1)),java.sql.Date.valueOf(month.atEndOfMonth()));
        var pending = corrections.pendingForSignoff(live.from(),live.to());
        var issues = AttendanceExceptions.merge(live,pending);
        String hash = digest(mapper,List.of(live,issues));
        return new Analysis(new Summary(period,month.isBefore(YearMonth.now(ApprovalCover.KUWAIT)),
                live.employees().size(),live.totals(),issues,pending.size(),hash,saved,
                saved!=null && "SIGNED".equals(saved.state()) && !hash.equals(saved.hash())),live);
    }

    @Transactional(readOnly=true)
    public Summary preview(String month) { return analyze(month,false).summary(); }

    static String validate(Summary view, Decision request) {
        var old = view.signature();
        boolean signed = old!=null && "SIGNED".equals(old.state());
        if (!view.hash().equals(request.hash()) || request.revision()!=(old==null?0:old.revision()))
            throw new IllegalArgumentException("Attendance changed. Refresh and review the month again.");
        if ("SIGN".equals(request.action())) {
            if (signed || !view.complete() || view.employees()==0 || view.pending()>0 || !request.reviewed())
                throw new IllegalArgumentException("Review a completed month and resolve pending corrections before signing.");
        } else if (!"REOPEN".equals(request.action()) || !signed) {
            throw new IllegalArgumentException("Only a signed month can be reopened.");
        }
        var reason = Objects.toString(request.reason(),"").trim();
        if (reason.isBlank() || reason.length()>500) throw new IllegalArgumentException("Enter a reason of up to 500 characters.");
        return reason;
    }

    @Transactional
    public Signature decide(UserPrincipal user, Decision request) {
        var view=analyze(request.month(),true).summary();
        String reason=validate(view,request);
        int next=request.revision()+1;
        var old=view.signature();
        boolean sign="SIGN".equals(request.action());
        String ref=sign ? "TA-"+view.month()+"-v"+next+"-"+view.hash().substring(0,12) : old.reference();
        String hash=sign ? view.hash() : old.hash();
        if (old==null) {
            jdbc.update("""
                INSERT INTO ta_month_review(report_month,review_state,report_hash,export_ref,reviewer,reviewed_at,reason,revision)
                VALUES (?,'SIGNED',?,?,?,UTC_TIMESTAMP(6)+INTERVAL 3 HOUR,?,?)
                """,view.month(),hash,ref,user.getUsername(),reason,next);
        } else {
            int count=jdbc.update("""
                UPDATE ta_month_review SET review_state=?, report_hash=?,export_ref=?,reviewer=?,
                   reviewed_at=UTC_TIMESTAMP(6)+INTERVAL 3 HOUR,reason=?,revision=?
                WHERE report_month=? AND revision=?
                """,sign?"SIGNED":"REOPENED",hash,ref,user.getUsername(),reason,next,view.month(),request.revision());
            if(count!=1) throw new IllegalArgumentException("Attendance changed. Refresh and review the month again.");
        }
        var saved=signature(view.month(),true);
        audit.record("MONTH_SIGNOFF",view.month(),request.action(),old,saved,reason);
        return saved;
    }

    @Transactional(readOnly=true)
    public Download export(String month, String reference, String language) throws Exception {
        var data=analyze(month,false);
        var view=data.summary();
        var saved=view.signature();
        if(saved==null || !saved.state().equals("SIGNED") || view.changed() || !saved.reference().equals(reference))
            throw new IllegalArgumentException("This signed export is no longer current.");
        return new Download(saved.reference()+".xlsx",exports.exportAttendanceToExcel(data.report(),language));
    }
}
