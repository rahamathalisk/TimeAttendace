package com.attendance.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Temporal;
import jakarta.persistence.TemporalType;
import java.io.Serializable;
import java.util.Date;
import java.util.Objects;

@Embeddable
public class TATimeAttendDataId implements Serializable {

    @Column(name = "EMPSEQ", nullable = false)
    private Integer empSeq;

    @Temporal(TemporalType.DATE)
    @Column(name = "TRNT_DT", nullable = false)
    private Date transactionDate;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "TRNT_TIME", nullable = false)
    private Date transactionTime;

    @Column(name = "TRNT_TYPE", nullable = false)
    private Integer transactionType;

    public TATimeAttendDataId() {}

    public TATimeAttendDataId(Integer empSeq, Date transactionDate, Date transactionTime, Integer transactionType) {
        this.empSeq = empSeq;
        this.transactionDate = transactionDate;
        this.transactionTime = transactionTime;
        this.transactionType = transactionType;
    }

    public Integer getEmpSeq() {
        return empSeq;
    }

    public void setEmpSeq(Integer empSeq) {
        this.empSeq = empSeq;
    }

    public Date getTransactionDate() {
        return transactionDate;
    }

    public void setTransactionDate(Date transactionDate) {
        this.transactionDate = transactionDate;
    }

    public Date getTransactionTime() {
        return transactionTime;
    }

    public void setTransactionTime(Date transactionTime) {
        this.transactionTime = transactionTime;
    }

    public Integer getTransactionType() {
        return transactionType;
    }

    public void setTransactionType(Integer transactionType) {
        this.transactionType = transactionType;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        TATimeAttendDataId that = (TATimeAttendDataId) o;
        return Objects.equals(empSeq, that.empSeq) &&
               Objects.equals(transactionDate, that.transactionDate) &&
               Objects.equals(transactionTime, that.transactionTime) &&
               Objects.equals(transactionType, that.transactionType);
    }

    @Override
    public int hashCode() {
        return Objects.hash(empSeq, transactionDate, transactionTime, transactionType);
    }
}
