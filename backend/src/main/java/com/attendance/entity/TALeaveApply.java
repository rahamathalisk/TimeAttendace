package com.attendance.entity;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import jakarta.persistence.*;
import java.io.IOException;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.ZoneId;
import java.util.Date;

@Entity
@Table(name = "ta_leave_apply")
public class TALeaveApply implements Serializable {
    @Transient
    private Integer workflowStep;
    @Transient
    private Integer workflowStepCount;

    @Transient private boolean approvalReminder;
    @Transient private boolean approvalOverdue;
    public boolean isApprovalReminder() { return approvalReminder; }
    public void setApprovalReminder(boolean value) { approvalReminder = value; }
    public boolean isApprovalOverdue() { return approvalOverdue; }
    public void setApprovalOverdue(boolean value) { approvalOverdue = value; }

    public Integer getWorkflowStep() { return workflowStep; }
    public void setWorkflowStep(Integer workflowStep) { this.workflowStep = workflowStep; }
    public Integer getWorkflowStepCount() { return workflowStepCount; }
    public void setWorkflowStepCount(Integer workflowStepCount) { this.workflowStepCount = workflowStepCount; }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "LEAVE_APP_ID")
    private Integer leaveAppId;

    @Column(name = "DOCNO", nullable = false)
    private Integer docNo;

    @Column(name = "CNTRYCD", nullable = false)
    private Integer cntryCd = 1;

    @Column(name = "EMPSEQ", nullable = false)
    private Integer empSeq;

    @Column(name = "EMPNO", length = 10, nullable = false)
    private String empNo;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "LEAVE_TYPE_ID", nullable = false)
    private TALeaveType leaveType;

    @Temporal(TemporalType.DATE)
    @Column(name = "FROM_DATE", nullable = false)
    @JsonSerialize(using = CalendarDateSerializer.class)
    private Date fromDate;

    @Temporal(TemporalType.DATE)
    @Column(name = "TO_DATE", nullable = false)
    @JsonSerialize(using = CalendarDateSerializer.class)
    private Date toDate;

    @Column(name = "TOTAL_DAYS", nullable = false)
    private BigDecimal totalDays;

    @Column(name = "IS_HALF_DAY", length = 1)
    private String isHalfDay = "N";

    @Column(name = "HALF_DAY_PERIOD", length = 15)
    private String halfDayPeriod; // 'FIRST_HALF', 'SECOND_HALF'

    @Column(name = "REASON", length = 500)
    private String reason;

    @Column(name = "CONTACT_ADDRESS", length = 300)
    private String contactAddress;

    @Column(name = "CONTACT_PHONE", length = 20)
    private String contactPhone;

    @Column(name = "ATTACHMENT_PATH", length = 500)
    private String attachmentPath;

    @Column(name = "ATTACHMENT_NAME", length = 255)
    private String attachmentName;

    @Temporal(TemporalType.DATE)
    @Column(name = "RESUMPTION_DATE")
    @JsonSerialize(using = CalendarDateSerializer.class)
    private Date resumptionDate;

    static final class CalendarDateSerializer extends JsonSerializer<Date> {
        private static final ZoneId KUWAIT = ZoneId.of("Asia/Kuwait");

        @Override
        public void serialize(Date value, JsonGenerator output, SerializerProvider provider) throws IOException {
            var day = value instanceof java.sql.Date date
                    ? date.toLocalDate() : value.toInstant().atZone(KUWAIT).toLocalDate();
            output.writeString(day.toString());
        }
    }

    @Column(name = "RESUMPTION_REMARKS", length = 500)
    private String resumptionRemarks;

    @Column(name = "RESUMPTION_STATUS", length = 20)
    private String resumptionStatus = "NONE"; // 'NONE', 'PENDING', 'APPROVED', 'REJECTED'

    @Column(name = "RESUMPTION_APPROVED_BY", length = 30)
    private String resumptionApprovedBy;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "RESUMPTION_APPROVED_DT")
    private Date resumptionApprovedDt;

    @Column(name = "ACTUAL_DAYS")
    private BigDecimal actualDays;

    @Column(name = "APPROVAL_STATUS", length = 20, nullable = false)
    private String approvalStatus = "PENDING"; // 'PENDING', 'APPROVED', 'REJECTED', 'CANCELLED'

    @Column(name = "STATUS", length = 1, nullable = false)
    private String status = "A";

    @Column(name = "CRE_BY", length = 30)
    private String creBy;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "CRE_DT")
    private Date creDt;

    @Column(name = "UPD_BY", length = 30)
    private String updBy;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "UPD_DT")
    private Date updDt;

    @Transient
    private String empName;

    @Transient
    private String deptName;

    public Integer getLeaveAppId() {
        return leaveAppId;
    }

    public void setLeaveAppId(Integer leaveAppId) {
        this.leaveAppId = leaveAppId;
    }

    public Integer getDocNo() {
        return docNo;
    }

    public void setDocNo(Integer docNo) {
        this.docNo = docNo;
    }

    public Integer getCntryCd() {
        return cntryCd;
    }

    public void setCntryCd(Integer cntryCd) {
        this.cntryCd = cntryCd;
    }

    public Integer getEmpSeq() {
        return empSeq;
    }

    public void setEmpSeq(Integer empSeq) {
        this.empSeq = empSeq;
    }

    public String getEmpNo() {
        return empNo;
    }

    public void setEmpNo(String empNo) {
        this.empNo = empNo;
    }

    public TALeaveType getLeaveType() {
        return leaveType;
    }

    public void setLeaveType(TALeaveType leaveType) {
        this.leaveType = leaveType;
    }

    public Integer getLeaveTypeId() {
        return leaveType != null ? leaveType.getLeaveTypeId() : null;
    }

    public String getLeaveCode() {
        return leaveType != null ? leaveType.getLeaveCode() : null;
    }

    public String getLeaveName() {
        return leaveType != null ? leaveType.getLeaveName() : null;
    }

    public String getEmpName() {
        return empName;
    }

    public void setEmpName(String empName) {
        this.empName = empName;
    }

    public String getDeptName() {
        return deptName;
    }

    public void setDeptName(String deptName) {
        this.deptName = deptName;
    }

    public Date getFromDate() {
        return fromDate;
    }

    public void setFromDate(Date fromDate) {
        this.fromDate = fromDate;
    }

    public Date getToDate() {
        return toDate;
    }

    public void setToDate(Date toDate) {
        this.toDate = toDate;
    }

    public BigDecimal getTotalDays() {
        return totalDays;
    }

    public void setTotalDays(BigDecimal totalDays) {
        this.totalDays = totalDays;
    }

    public String getIsHalfDay() {
        return isHalfDay;
    }

    public void setIsHalfDay(String isHalfDay) {
        this.isHalfDay = isHalfDay;
    }

    public String getHalfDayPeriod() {
        return halfDayPeriod;
    }

    public void setHalfDayPeriod(String halfDayPeriod) {
        this.halfDayPeriod = halfDayPeriod;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public String getContactAddress() {
        return contactAddress;
    }

    public void setContactAddress(String contactAddress) {
        this.contactAddress = contactAddress;
    }

    public String getContactPhone() {
        return contactPhone;
    }

    public void setContactPhone(String contactPhone) {
        this.contactPhone = contactPhone;
    }

    public String getAttachmentPath() {
        return attachmentPath;
    }

    public void setAttachmentPath(String attachmentPath) {
        this.attachmentPath = attachmentPath;
    }

    public String getAttachmentName() {
        return attachmentName;
    }

    public void setAttachmentName(String attachmentName) {
        this.attachmentName = attachmentName;
    }

    public String getApprovalStatus() {
        return approvalStatus;
    }

    public void setApprovalStatus(String approvalStatus) {
        this.approvalStatus = approvalStatus;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getCreBy() {
        return creBy;
    }

    public void setCreBy(String creBy) {
        this.creBy = creBy;
    }

    public Date getCreDt() {
        return creDt;
    }

    public void setCreDt(Date creDt) {
        this.creDt = creDt;
    }

    public String getUpdBy() {
        return updBy;
    }

    public void setUpdBy(String updBy) {
        this.updBy = updBy;
    }

    public Date getResumptionDate() {
        return resumptionDate;
    }

    public void setResumptionDate(Date resumptionDate) {
        this.resumptionDate = resumptionDate;
    }

    public String getResumptionRemarks() {
        return resumptionRemarks;
    }

    public void setResumptionRemarks(String resumptionRemarks) {
        this.resumptionRemarks = resumptionRemarks;
    }

    public String getResumptionStatus() {
        return resumptionStatus;
    }

    public void setResumptionStatus(String resumptionStatus) {
        this.resumptionStatus = resumptionStatus;
    }

    public String getResumptionApprovedBy() {
        return resumptionApprovedBy;
    }

    public void setResumptionApprovedBy(String resumptionApprovedBy) {
        this.resumptionApprovedBy = resumptionApprovedBy;
    }

    public Date getResumptionApprovedDt() {
        return resumptionApprovedDt;
    }

    public void setResumptionApprovedDt(Date resumptionApprovedDt) {
        this.resumptionApprovedDt = resumptionApprovedDt;
    }

    public BigDecimal getActualDays() {
        return actualDays;
    }

    public void setActualDays(BigDecimal actualDays) {
        this.actualDays = actualDays;
    }

    public Date getUpdDt() {
        return updDt;
    }

    public void setUpdDt(Date updDt) {
        this.updDt = updDt;
    }
}
