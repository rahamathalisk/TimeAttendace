package com.attendance.entity;

import jakarta.persistence.*;
import java.util.Date;

@Entity
@Table(name = "ta_deptlocation")
public class TADeptLocation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "DeptLocSeq")
    private Integer deptLocSeq;

    @Column(name = "CntryCd")
    private Integer cntryCd = 1;

    @Column(name = "DeptCode")
    private Integer deptCode;

    @Column(name = "LocCode")
    private Integer locCode;

    @Column(name = "Status", length = 1)
    private String status = "A";

    @Column(name = "CreBy", length = 45)
    private String creBy;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "CreDate")
    private Date creDate;

    @Column(name = "UpdBy", length = 45)
    private String updBy;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "UpdDate")
    private Date updDate;

    public Integer getDeptLocSeq() {
        return deptLocSeq;
    }

    public void setDeptLocSeq(Integer deptLocSeq) {
        this.deptLocSeq = deptLocSeq;
    }

    public Integer getDeptLocId() {
        return deptLocSeq;
    }

    public Integer getId() {
        return deptLocSeq;
    }

    public Integer getCntryCd() {
        return cntryCd;
    }

    public void setCntryCd(Integer cntryCd) {
        this.cntryCd = cntryCd;
    }

    public Integer getDeptCode() {
        return deptCode;
    }

    public void setDeptCode(Integer deptCode) {
        this.deptCode = deptCode;
    }

    public Integer getLocCode() {
        return locCode;
    }

    public void setLocCode(Integer locCode) {
        this.locCode = locCode;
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

    public Date getCreDate() {
        return creDate;
    }

    public void setCreDate(Date creDate) {
        this.creDate = creDate;
    }

    public String getUpdBy() {
        return updBy;
    }

    public void setUpdBy(String updBy) {
        this.updBy = updBy;
    }

    public Date getUpdDate() {
        return updDate;
    }

    public void setUpdDate(Date updDate) {
        this.updDate = updDate;
    }

    @Transient
    private String deptName;

    @Transient
    private String locName;

    public String getDeptName() {
        return deptName;
    }

    public void setDeptName(String deptName) {
        this.deptName = deptName;
    }

    public String getLocName() {
        return locName;
    }

    public void setLocName(String locName) {
        this.locName = locName;
    }

    public String getLocationName() {
        return locName;
    }
}
