package com.attendance.entity;

import jakarta.persistence.*;
import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;

@Entity
@Table(name = "ta_leave_type")
public class TALeaveType implements Serializable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "LEAVE_TYPE_ID")
    private Integer leaveTypeId;

    @Column(name = "CNTRYCD", nullable = false)
    private Integer cntryCd = 1;

    @Column(name = "LEAVE_CODE", length = 10, nullable = false)
    private String leaveCode;

    @Column(name = "LEAVE_NAME", length = 100, nullable = false)
    private String leaveName;

    @Column(name = "LEAVE_NAME_AR", length = 100)
    private String leaveNameAr;

    @Column(name = "MAX_DAYS_PER_YEAR", nullable = false)
    private BigDecimal maxDaysPerYear = BigDecimal.ZERO;

    @Column(name = "MONTHLY_ACCRUAL_DAYS", nullable = false)
    private BigDecimal monthlyAccrualDays = new BigDecimal("2.50");

    @Column(name = "IS_PAID", length = 1, nullable = false)
    private String isPaid = "Y";

    @Column(name = "REQUIRES_ATTACHMENT", length = 1)
    private String requiresAttachment = "N";

    @Column(name = "ALLOW_HALF_DAY", length = 1)
    private String allowHalfDay = "Y";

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

    public Integer getLeaveTypeId() {
        return leaveTypeId;
    }

    public void setLeaveTypeId(Integer leaveTypeId) {
        this.leaveTypeId = leaveTypeId;
    }

    public Integer getCntryCd() {
        return cntryCd;
    }

    public void setCntryCd(Integer cntryCd) {
        this.cntryCd = cntryCd;
    }

    public String getLeaveCode() {
        return leaveCode;
    }

    public void setLeaveCode(String leaveCode) {
        this.leaveCode = leaveCode;
    }

    public String getLeaveName() {
        return leaveName;
    }

    public void setLeaveName(String leaveName) {
        this.leaveName = leaveName;
    }

    public String getLeaveNameAr() {
        return leaveNameAr;
    }

    public void setLeaveNameAr(String leaveNameAr) {
        this.leaveNameAr = leaveNameAr;
    }

    public BigDecimal getMaxDaysPerYear() {
        return maxDaysPerYear;
    }

    public void setMaxDaysPerYear(BigDecimal maxDaysPerYear) {
        this.maxDaysPerYear = maxDaysPerYear;
    }

    public BigDecimal getMonthlyAccrualDays() {
        return monthlyAccrualDays;
    }

    public void setMonthlyAccrualDays(BigDecimal monthlyAccrualDays) {
        this.monthlyAccrualDays = monthlyAccrualDays;
    }

    public String getIsPaid() {
        return isPaid;
    }

    public void setIsPaid(String isPaid) {
        this.isPaid = isPaid;
    }

    public String getRequiresAttachment() {
        return requiresAttachment;
    }

    public void setRequiresAttachment(String requiresAttachment) {
        this.requiresAttachment = requiresAttachment;
    }

    public String getAllowHalfDay() {
        return allowHalfDay;
    }

    public void setAllowHalfDay(String allowHalfDay) {
        this.allowHalfDay = allowHalfDay;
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

    public Date getUpdDt() {
        return updDt;
    }

    public void setUpdDt(Date updDt) {
        this.updDt = updDt;
    }
}
