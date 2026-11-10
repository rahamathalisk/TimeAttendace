package com.attendance.entity;

import jakarta.persistence.*;
import java.util.Date;

@Entity
@Table(name = "ta_company")
public class TACompany {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "CompCd")
    private Integer compCd;

    @Column(name = "CntryCd")
    private Integer cntryCd = 1;

    @Column(name = "CompName", length = 150)
    private String compName;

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

    public Integer getCompCd() {
        return compCd;
    }

    public void setCompCd(Integer compCd) {
        this.compCd = compCd;
    }

    public Integer getCntryCd() {
        return cntryCd;
    }

    public void setCntryCd(Integer cntryCd) {
        this.cntryCd = cntryCd;
    }

    public String getCompName() {
        return compName;
    }

    public void setCompName(String compName) {
        this.compName = compName;
    }

    public String getCompanyName() {
        return compName;
    }

    public void setCompanyName(String companyName) {
        this.compName = companyName;
    }

    public Integer getCompCod() {
        return compCd;
    }

    public void setCompCod(Integer compCod) {
        this.compCd = compCod;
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
