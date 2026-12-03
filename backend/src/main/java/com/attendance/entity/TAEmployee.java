package com.attendance.entity;

import jakarta.persistence.*;
import java.io.Serializable;
import java.util.Date;

@Entity
@Table(name = "ta_employee")
public class TAEmployee implements Serializable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "EmpSeq")
    private Integer empSeq;

    @Column(name = "CntryCd")
    private Integer cntryCd = 1;

    @Column(name = "EmpNo", length = 10, nullable = false)
    private String empNo;

    @Column(name = "CompCode")
    private Integer compCode = 1;

    @Column(name = "EmpName", length = 300)
    private String empName;

    @Column(name = "ArEmpName", length = 300)
    private String arEmpName;

    @Column(name = "Gender", length = 10)
    private String gender;

    @Column(name = "DesigCode", length = 200)
    private String desigCode;

    @Column(name = "DeptCode")
    private Integer deptCode;

    @Column(name = "LocCode")
    private Integer locCode;

    @Temporal(TemporalType.DATE)
    @Column(name = "Doj")
    private Date doj;

    @Temporal(TemporalType.DATE)
    @Column(name = "Dob")
    private Date dob;

    @Column(name = "Email", length = 60)
    private String email;

    @Column(name = "Mobile")
    private Integer mobile;

    @Lob
    @Column(name = "Photo", columnDefinition = "BLOB")
    private byte[] photo;

    @Column(name = "Status", length = 1, nullable = false)
    private String status = "A";

    @Column(name = "JrsrInd", length = 1)
    private String jrsrInd;

    @Column(name = "Nationality", length = 100)
    private String nationality;

    @Temporal(TemporalType.DATE)
    @Column(name = "TerminateDate")
    private Date terminateDate;

    @Column(name = "CreBy", length = 30)
    private String creBy;

    @Column(name = "CreIp", length = 30)
    private String creIp;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "CreDate")
    private Date creDate;

    @Column(name = "CreProg", length = 30)
    private String creProg;

    @Column(name = "UpdBy", length = 30)
    private String updBy;

    @Column(name = "UpdIP", length = 30)
    private String updIp;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "UpdDate")
    private Date updDate;

    @Column(name = "UpdProg", length = 30)
    private String updProg;

    public Integer getEmpSeq() {
        return empSeq;
    }

    public void setEmpSeq(Integer empSeq) {
        this.empSeq = empSeq;
    }

    public Integer getCntryCd() {
        return cntryCd;
    }

    public void setCntryCd(Integer cntryCd) {
        this.cntryCd = cntryCd;
    }

    public String getEmpNo() {
        return empNo;
    }

    public void setEmpNo(String empNo) {
        this.empNo = empNo;
    }

    public Integer getCompCode() {
        return compCode;
    }

    public void setCompCode(Integer compCode) {
        this.compCode = compCode;
    }

    public String getEmpName() {
        return empName;
    }

    public void setEmpName(String empName) {
        this.empName = empName;
    }

    public String getArEmpName() {
        return arEmpName;
    }

    public void setArEmpName(String arEmpName) {
        this.arEmpName = arEmpName;
    }

    public String getGender() {
        return gender;
    }

    public void setGender(String gender) {
        this.gender = gender;
    }

    public String getDesigCode() {
        return desigCode;
    }

    public void setDesigCode(String desigCode) {
        this.desigCode = desigCode;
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

    public Date getDoj() {
        return doj;
    }

    public void setDoj(Date doj) {
        this.doj = doj;
    }

    public Date getDob() {
        return dob;
    }

    public void setDob(Date dob) {
        this.dob = dob;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public Integer getMobile() {
        return mobile;
    }

    public void setMobile(Integer mobile) {
        this.mobile = mobile;
    }

    public byte[] getPhoto() {
        return photo;
    }

    public void setPhoto(byte[] photo) {
        this.photo = photo;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getJrsrInd() {
        return jrsrInd;
    }

    public void setJrsrInd(String jrsrInd) {
        this.jrsrInd = jrsrInd;
    }

    public String getNationality() {
        return nationality;
    }

    public void setNationality(String nationality) {
        this.nationality = nationality;
    }

    public Date getTerminateDate() {
        return terminateDate;
    }

    public void setTerminateDate(Date terminateDate) {
        this.terminateDate = terminateDate;
    }

    public String getCreBy() {
        return creBy;
    }

    public void setCreBy(String creBy) {
        this.creBy = creBy;
    }

    public String getCreIp() {
        return creIp;
    }

    public void setCreIp(String creIp) {
        this.creIp = creIp;
    }

    public Date getCreDate() {
        return creDate;
    }

    public void setCreDate(Date creDate) {
        this.creDate = creDate;
    }

    public String getCreProg() {
        return creProg;
    }

    public void setCreProg(String creProg) {
        this.creProg = creProg;
    }

    public String getUpdBy() {
        return updBy;
    }

    public void setUpdBy(String updBy) {
        this.updBy = updBy;
    }

    public String getUpdIp() {
        return updIp;
    }

    public void setUpdIp(String updIp) {
        this.updIp = updIp;
    }

    public Date getUpdDate() {
        return updDate;
    }

    public void setUpdDate(Date updDate) {
        this.updDate = updDate;
    }

    public String getUpdProg() {
        return updProg;
    }

    public void setUpdProg(String updProg) {
        this.updProg = updProg;
    }

    @Transient
    private Integer shiftGrp;

    @Transient
    private String deptName;

    @Transient
    private String locName;

    @Transient
    private String desigName;

    public Integer getShiftGrp() {
        return shiftGrp;
    }

    public void setShiftGrp(Integer shiftGrp) {
        this.shiftGrp = shiftGrp;
    }

    public Integer getShiftGrpCd() {
        return shiftGrp;
    }

    public void setShiftGrpCd(Integer shiftGrpCd) {
        this.shiftGrp = shiftGrpCd;
    }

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

    public String getDesigName() {
        return desigName;
    }

    public void setDesigName(String desigName) {
        this.desigName = desigName;
    }

    public void setPhotoBase64(String base64) {
        if (base64 == null) {
            return;
        }
        String clean = base64.trim();
        if (clean.isEmpty()) {
            this.photo = new byte[0];
            return;
        }
        int commaIdx = clean.indexOf(',');
        if (commaIdx >= 0) {
            clean = clean.substring(commaIdx + 1);
        }
        try {
            this.photo = java.util.Base64.getDecoder().decode(clean);
        } catch (Exception ignored) {}
    }

    public String getPhotoBase64() {
        if (this.photo == null || this.photo.length == 0) {
            return null;
        }
        return "data:image/jpeg;base64," + java.util.Base64.getEncoder().encodeToString(this.photo);
    }
}
