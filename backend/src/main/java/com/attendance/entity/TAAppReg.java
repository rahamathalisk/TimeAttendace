package com.attendance.entity;

import jakarta.persistence.*;
import java.io.Serializable;
import java.util.Date;

@Entity
@Table(name = "ta_app_reg")
public class TAAppReg implements Serializable {

    @Id
    @Column(name = "USER_ID", length = 50, nullable = false)
    private String userId;

    @Column(name = "CNTRYCD", nullable = false)
    private Integer cntryCd = 1;

    @Column(name = "COMPCD")
    private Integer compCd = 1;

    @Column(name = "PASSWORD", length = 120, nullable = false)
    private String password;

    @Column(name = "TOKEN", length = 15)
    private String token;

    @Column(name = "MOBILE")
    private Integer mobile;

    @Column(name = "USER_ROLE", nullable = false)
    private Integer userRole;

    @Column(name = "STATUS", length = 1, nullable = false)
    private String status = "A";

    @Column(name = "EMAIL", length = 60)
    private String email;

    @Column(name = "NAME", length = 100)
    private String name;

    @Column(name = "EmpNo", length = 45)
    private String empNo;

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

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public Integer getCntryCd() {
        return cntryCd;
    }

    public void setCntryCd(Integer cntryCd) {
        this.cntryCd = cntryCd;
    }

    public Integer getCompCd() {
        return compCd;
    }

    public void setCompCd(Integer compCd) {
        this.compCd = compCd;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getToken() {
        return token;
    }

    public void setToken(String token) {
        this.token = token;
    }

    public Integer getMobile() {
        return mobile;
    }

    public void setMobile(Integer mobile) {
        this.mobile = mobile;
    }

    public Integer getUserRole() {
        return userRole;
    }

    public void setUserRole(Integer userRole) {
        this.userRole = userRole;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getEmpNo() {
        return empNo;
    }

    public void setEmpNo(String empNo) {
        this.empNo = empNo;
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
