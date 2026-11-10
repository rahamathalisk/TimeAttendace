package com.attendance.entity;

import jakarta.persistence.*;
import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;

@Entity
@Table(name = "ta_leave_accrual_log")
public class TALeaveAccrualLog implements Serializable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ACCRUAL_ID")
    private Integer accrualId;

    @Column(name = "EMPSEQ", nullable = false)
    private Integer empSeq;

    @Column(name = "EMPNO", length = 10, nullable = false)
    private String empNo;

    @Column(name = "EMP_NAME", length = 100)
    private String empName;

    @Column(name = "LEAVE_TYPE_ID", nullable = false)
    private Integer leaveTypeId;

    @Column(name = "LEAVE_CODE", length = 20)
    private String leaveCode;

    @Column(name = "LEAVE_YEAR", nullable = false)
    private Integer leaveYear;

    @Column(name = "ACCRUAL_MONTH", length = 7)
    private String accrualMonth;

    @Column(name = "ACCRUAL_TYPE", length = 30, nullable = false)
    private String accrualType;

    @Column(name = "DAYS_ADDED", nullable = false)
    private BigDecimal daysAdded = BigDecimal.ZERO;

    @Column(name = "DAYS_CREDITED", nullable = false)
    private BigDecimal daysCredited = BigDecimal.ZERO;

    @Column(name = "DAYS_IGNORED_ABOVE_90", nullable = false)
    private BigDecimal daysIgnoredAbove90 = BigDecimal.ZERO;

    @Column(name = "BALANCE_BEFORE", nullable = false)
    private BigDecimal balanceBefore = BigDecimal.ZERO;

    @Column(name = "BALANCE_AFTER", nullable = false)
    private BigDecimal balanceAfter = BigDecimal.ZERO;

    @Column(name = "TOTAL_EXCESS_TRACKED", nullable = false)
    private BigDecimal totalExcessTracked = BigDecimal.ZERO;

    @Column(name = "REMARKS", length = 500)
    private String remarks;

    @Column(name = "CRE_BY", length = 30)
    private String creBy;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "CRE_DT")
    private Date creDt;

    public Integer getAccrualId() {
        return accrualId;
    }

    public void setAccrualId(Integer accrualId) {
        this.accrualId = accrualId;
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

    public String getEmpName() {
        return empName;
    }

    public void setEmpName(String empName) {
        this.empName = empName;
    }

    public Integer getLeaveTypeId() {
        return leaveTypeId;
    }

    public void setLeaveTypeId(Integer leaveTypeId) {
        this.leaveTypeId = leaveTypeId;
    }

    public String getLeaveCode() {
        return leaveCode;
    }

    public void setLeaveCode(String leaveCode) {
        this.leaveCode = leaveCode;
    }

    public Integer getLeaveYear() {
        return leaveYear;
    }

    public void setLeaveYear(Integer leaveYear) {
        this.leaveYear = leaveYear;
    }

    public String getAccrualMonth() {
        return accrualMonth;
    }

    public void setAccrualMonth(String accrualMonth) {
        this.accrualMonth = accrualMonth;
    }

    public String getAccrualType() {
        return accrualType;
    }

    public void setAccrualType(String accrualType) {
        this.accrualType = accrualType;
    }

    public BigDecimal getDaysAdded() {
        return daysAdded;
    }

    public void setDaysAdded(BigDecimal daysAdded) {
        this.daysAdded = daysAdded;
    }

    public BigDecimal getDaysCredited() {
        return daysCredited;
    }

    public void setDaysCredited(BigDecimal daysCredited) {
        this.daysCredited = daysCredited;
    }

    public BigDecimal getDaysIgnoredAbove90() {
        return daysIgnoredAbove90;
    }

    public void setDaysIgnoredAbove90(BigDecimal daysIgnoredAbove90) {
        this.daysIgnoredAbove90 = daysIgnoredAbove90;
    }

    public BigDecimal getBalanceBefore() {
        return balanceBefore;
    }

    public void setBalanceBefore(BigDecimal balanceBefore) {
        this.balanceBefore = balanceBefore;
    }

    public BigDecimal getBalanceAfter() {
        return balanceAfter;
    }

    public void setBalanceAfter(BigDecimal balanceAfter) {
        this.balanceAfter = balanceAfter;
    }

    public BigDecimal getTotalExcessTracked() {
        return totalExcessTracked;
    }

    public void setTotalExcessTracked(BigDecimal totalExcessTracked) {
        this.totalExcessTracked = totalExcessTracked;
    }

    public String getRemarks() {
        return remarks;
    }

    public void setRemarks(String remarks) {
        this.remarks = remarks;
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
}

