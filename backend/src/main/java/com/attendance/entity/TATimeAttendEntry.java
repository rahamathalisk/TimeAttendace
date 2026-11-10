package com.attendance.entity;

import jakarta.persistence.*;
import java.io.Serializable;
import java.util.Date;

@Entity
@Table(name = "ta_time_attend_entry")
public class TATimeAttendEntry implements Serializable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "DOCNO")
    private Integer docNo;

    @Column(name = "CNTRYCD", nullable = false)
    private Integer cntryCd = 1;

    @Temporal(TemporalType.DATE)
    @Column(name = "TRNT_DT", nullable = false)
    private Date transactionDate;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "TRNT_TIME")
    private Date transactionTime;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "TRNT_TIME_TO")
    private Date transactionTimeTo;

    @Column(name = "TRNT_TYPE", length = 1)
    private String transactionType; // '1' = In, '2' = Out, 'P' = Permission, 'C' = Outside duty

    @Column(name = "EMPNO", length = 8)
    private String empNo;

    @Column(name = "EMPSEQ")
    private Integer empSeq;

    @Temporal(TemporalType.DATE)
    @Column(name = "DOCDT")
    private Date docDt;

    @Column(name = "STATUS", length = 1)
    private String status = "A";

    @Column(name = "REMARKS", length = 500)
    private String remarks;

    @Column(name = "WORK_LOCATION", length = 500)
    private String workLocation;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "WORK_START_TIME")
    private Date workStartTime;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "WORK_END_TIME")
    private Date workEndTime;

    @Column(name = "WORK_START_GEOLOC", length = 50)
    private String workStartGeoloc;

    @Column(name = "WORK_END_GEOLOC", length = 50)
    private String workEndGeoloc;

    @Column(name = "WORK_START_ADDRS", length = 1000)
    private String workStartAddrs;

    @Column(name = "WORK_END_ADDRS", length = 1000)
    private String workEndAddrs;

    @Column(name = "CRE_BY", length = 15)
    private String creBy;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "CRE_DT")
    private Date creDt;

    @Column(name = "UPD_BY", length = 15)
    private String updBy;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "UPD_DT")
    private Date updDt;

    @Column(name = "AUTH_TYPE", length = 10)
    private String authType;

    @Column(name = "NO_OF_HRS", length = 45)
    private String noOfHrs;

    public String getNoOfHrs() {
        return noOfHrs;
    }

    public void setNoOfHrs(String noOfHrs) {
        this.noOfHrs = noOfHrs;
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

    public Date getTransactionTimeTo() {
        return transactionTimeTo;
    }

    public void setTransactionTimeTo(Date transactionTimeTo) {
        this.transactionTimeTo = transactionTimeTo;
    }

    public String getTransactionType() {
        return transactionType;
    }

    public void setTransactionType(String transactionType) {
        this.transactionType = transactionType;
    }

    public String getEmpNo() {
        return empNo;
    }

    public void setEmpNo(String empNo) {
        this.empNo = empNo;
    }

    public Integer getEmpSeq() {
        return empSeq;
    }

    public void setEmpSeq(Integer empSeq) {
        this.empSeq = empSeq;
    }

    public Date getDocDt() {
        return docDt;
    }

    public void setDocDt(Date docDt) {
        this.docDt = docDt;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getRemarks() {
        return remarks;
    }

    public void setRemarks(String remarks) {
        this.remarks = remarks;
    }

    public String getWorkLocation() {
        return workLocation;
    }

    public void setWorkLocation(String workLocation) {
        this.workLocation = workLocation;
    }

    public Date getWorkStartTime() {
        return workStartTime;
    }

    public void setWorkStartTime(Date workStartTime) {
        this.workStartTime = workStartTime;
    }

    public Date getWorkEndTime() {
        return workEndTime;
    }

    public void setWorkEndTime(Date workEndTime) {
        this.workEndTime = workEndTime;
    }

    public String getWorkStartGeoloc() {
        return workStartGeoloc;
    }

    public void setWorkStartGeoloc(String workStartGeoloc) {
        this.workStartGeoloc = workStartGeoloc;
    }

    public String getWorkEndGeoloc() {
        return workEndGeoloc;
    }

    public void setWorkEndGeoloc(String workEndGeoloc) {
        this.workEndGeoloc = workEndGeoloc;
    }

    public String getWorkStartAddrs() {
        return workStartAddrs;
    }

    public void setWorkStartAddrs(String workStartAddrs) {
        this.workStartAddrs = workStartAddrs;
    }

    public String getWorkEndAddrs() {
        return workEndAddrs;
    }

    public void setWorkEndAddrs(String workEndAddrs) {
        this.workEndAddrs = workEndAddrs;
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

    public String getAuthType() {
        return authType;
    }

    public void setAuthType(String authType) {
        this.authType = authType;
    }
}
