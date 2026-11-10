package com.attendance.entity;

import jakarta.persistence.*;
import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;

@Entity
@Table(name = "ta_leave_balance")
public class TALeaveBalance implements Serializable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "BALANCE_ID")
    private Integer balanceId;

    @Column(name = "CNTRYCD", nullable = false)
    private Integer cntryCd = 1;

    @Column(name = "EMPSEQ", nullable = false)
    private Integer empSeq;

    @Column(name = "EMPNO", length = 10, nullable = false)
    private String empNo;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "LEAVE_TYPE_ID", nullable = false)
    private TALeaveType leaveType;

    @Column(name = "LEAVE_YEAR", nullable = false)
    private Integer leaveYear;

    @Column(name = "OPENING_BALANCE", nullable = false)
    private BigDecimal openingBalance = BigDecimal.ZERO;

    @Column(name = "ACCRUED_DAYS", nullable = false)
    private BigDecimal accruedDays = BigDecimal.ZERO;

    @Column(name = "ENTITLED_DAYS", nullable = false)
    private BigDecimal entitledDays = BigDecimal.ZERO;

    @Column(name = "USED_DAYS", nullable = false)
    private BigDecimal usedDays = BigDecimal.ZERO;

    @Column(name = "PENDING_DAYS", nullable = false)
    private BigDecimal pendingDays = BigDecimal.ZERO;

    @Column(name = "EXCESS_DAYS", nullable = false)
    private BigDecimal excessDays = BigDecimal.ZERO;

    @Column(name = "LAST_ACCRUAL_MONTH", length = 7)
    private String lastAccrualMonth;

    @Column(name = "BALANCE_DAYS", insertable = false, updatable = false)
    private BigDecimal balanceDays;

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

    public Integer getBalanceId() {
        return balanceId;
    }

    public void setBalanceId(Integer balanceId) {
        this.balanceId = balanceId;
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

    public Integer getLeaveYear() {
        return leaveYear;
    }

    public void setLeaveYear(Integer leaveYear) {
        this.leaveYear = leaveYear;
    }

    public BigDecimal getOpeningBalance() {
        return openingBalance;
    }

    public void setOpeningBalance(BigDecimal openingBalance) {
        this.openingBalance = openingBalance;
    }

    public BigDecimal getAccruedDays() {
        return accruedDays;
    }

    public void setAccruedDays(BigDecimal accruedDays) {
        this.accruedDays = accruedDays;
    }

    public BigDecimal getEntitledDays() {
        return entitledDays;
    }

    public void setEntitledDays(BigDecimal entitledDays) {
        this.entitledDays = entitledDays;
    }

    public BigDecimal getUsedDays() {
        return usedDays;
    }

    public void setUsedDays(BigDecimal usedDays) {
        this.usedDays = usedDays;
    }

    public BigDecimal getPendingDays() {
        return pendingDays;
    }

    public void setPendingDays(BigDecimal pendingDays) {
        this.pendingDays = pendingDays;
    }

    public BigDecimal getExcessDays() {
        return excessDays != null ? excessDays : BigDecimal.ZERO;
    }

    public void setExcessDays(BigDecimal excessDays) {
        this.excessDays = excessDays;
    }

    public String getLastAccrualMonth() {
        return lastAccrualMonth;
    }

    public void setLastAccrualMonth(String lastAccrualMonth) {
        this.lastAccrualMonth = lastAccrualMonth;
    }

    public BigDecimal getBalanceDays() {
        BigDecimal total = (openingBalance != null ? openingBalance : BigDecimal.ZERO)
                .add(accruedDays != null ? accruedDays : BigDecimal.ZERO)
                .add(entitledDays != null ? entitledDays : BigDecimal.ZERO);
        BigDecimal subtracted = (usedDays != null ? usedDays : BigDecimal.ZERO)
                .add(pendingDays != null ? pendingDays : BigDecimal.ZERO);
        BigDecimal raw = total.subtract(subtracted);
        if (leaveType != null && "ANNUAL".equalsIgnoreCase(leaveType.getLeaveCode())
                && raw.compareTo(new BigDecimal("90.00")) > 0) {
            return new BigDecimal("90.00");
        }
        return raw;
    }

    public void setBalanceDays(BigDecimal balanceDays) {
        this.balanceDays = balanceDays;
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
