package com.attendance.entity;

import jakarta.persistence.*;
import java.util.Date;

@Entity
@Table(name = "ta_department")
public class TADepartment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "DeptCode")
    private Integer deptCode;

    @Column(name = "DeptName", length = 100)
    private String deptName;

    @Column(name = "Status", length = 1)
    private String status = "A";

    @Column(name = "CreBy", length = 30)
    private String creBy;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "CreDate")
    private Date creDate;

    @Column(name = "UpdBy", length = 30)
    private String updBy;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "UpdDate")
    private Date updDate;

    @Transient
    private Integer cntryCd = 1;

    @Column(name = "DeptNameAr", length = 100)
    private String deptNameAr;

    @Transient
    private String deptShortName;

    public Integer getCntryCd() {
        return cntryCd;
    }

    public void setCntryCd(Integer cntryCd) {
        this.cntryCd = cntryCd;
    }

    public String getDeptNameAr() {
        return deptNameAr;
    }

    public void setDeptNameAr(String deptNameAr) {
        this.deptNameAr = deptNameAr;
    }

    public String getDeptShortName() {
        return deptShortName;
    }

    public void setDeptShortName(String deptShortName) {
        this.deptShortName = deptShortName;
    }

    public Integer getDeptCode() {
        return deptCode;
    }

    public void setDeptCode(Integer deptCode) {
        this.deptCode = deptCode;
    }

    public String getDeptName() {
        return deptName;
    }

    public void setDeptName(String deptName) {
        this.deptName = deptName;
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
}
