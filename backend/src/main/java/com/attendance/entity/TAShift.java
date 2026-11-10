package com.attendance.entity;

import jakarta.persistence.*;
import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;

@Entity
@Table(name = "ta_shift")
public class TAShift implements Serializable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ShiftId")
    private Integer shiftId;

    @Column(name = "CNTRYCD")
    private Integer cntryCd = 1;

    @Column(name = "EMPNO", length = 8, nullable = false)
    private String empNo;

    @Column(name = "EMPSEQ", nullable = false)
    private Integer empSeq;

    @Column(name = "ShiftCode1")
    private Integer shiftCode1;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "shift1from")
    private Date shift1From;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "shift1To")
    private Date shift1To;

    @Column(name = "Shiftcode2")
    private Integer shiftCode2;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "Shift2From")
    private Date shift2From;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "Shift2To")
    private Date shift2To;

    @Column(name = "graceInTime")
    private Integer graceInTime;

    @Column(name = "GraceOutTime")
    private Integer graceOutTime;

    @Column(name = "location")
    private Integer location;

    @Column(name = "DeptCode")
    private Integer deptCode;

    @Column(name = "ShiftGrp", nullable = false)
    private Integer shiftGrp;

    @Column(name = "WorkHours")
    private BigDecimal workHours;

    @Temporal(TemporalType.DATE)
    @Column(name = "EffectiveFrom")
    private Date effectiveFrom;

    @Column(name = "CreBy", length = 15, nullable = false)
    private String creBy;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "CreDate")
    private Date creDate;

    @Column(name = "UpdBy", length = 15)
    private String updBy;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "UpdDate")
    private Date updDate;

    @Column(name = "Creprogid", length = 30)
    private String creProgId;

    @Column(name = "Updprogid", length = 30)
    private String updProgId;

    public Integer getShiftId() {
        return shiftId;
    }

    public void setShiftId(Integer shiftId) {
        this.shiftId = shiftId;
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

    public Integer getEmpSeq() {
        return empSeq;
    }

    public void setEmpSeq(Integer empSeq) {
        this.empSeq = empSeq;
    }

    public Integer getShiftCode1() {
        return shiftCode1;
    }

    public void setShiftCode1(Integer shiftCode1) {
        this.shiftCode1 = shiftCode1;
    }

    public Date getShift1From() {
        return shift1From;
    }

    public void setShift1From(Date shift1From) {
        this.shift1From = shift1From;
    }

    public Date getShift1To() {
        return shift1To;
    }

    public void setShift1To(Date shift1To) {
        this.shift1To = shift1To;
    }

    public Integer getShiftCode2() {
        return shiftCode2;
    }

    public void setShiftCode2(Integer shiftCode2) {
        this.shiftCode2 = shiftCode2;
    }

    public Date getShift2From() {
        return shift2From;
    }

    public void setShift2From(Date shift2From) {
        this.shift2From = shift2From;
    }

    public Date getShift2To() {
        return shift2To;
    }

    public void setShift2To(Date shift2To) {
        this.shift2To = shift2To;
    }

    public Integer getGraceInTime() {
        return graceInTime;
    }

    public void setGraceInTime(Integer graceInTime) {
        this.graceInTime = graceInTime;
    }

    public Integer getGraceOutTime() {
        return graceOutTime;
    }

    public void setGraceOutTime(Integer graceOutTime) {
        this.graceOutTime = graceOutTime;
    }

    public Integer getLocation() {
        return location;
    }

    public void setLocation(Integer location) {
        this.location = location;
    }

    public Integer getDeptCode() {
        return deptCode;
    }

    public void setDeptCode(Integer deptCode) {
        this.deptCode = deptCode;
    }

    public Integer getShiftGrp() {
        return shiftGrp;
    }

    public void setShiftGrp(Integer shiftGrp) {
        this.shiftGrp = shiftGrp;
    }

    public BigDecimal getWorkHours() {
        return workHours;
    }

    public void setWorkHours(BigDecimal workHours) {
        this.workHours = workHours;
    }

    public Date getEffectiveFrom() {
        return effectiveFrom;
    }

    public void setEffectiveFrom(Date effectiveFrom) {
        this.effectiveFrom = effectiveFrom;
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

    public String getCreProgId() {
        return creProgId;
    }

    public void setCreProgId(String creProgId) {
        this.creProgId = creProgId;
    }

    public String getUpdProgId() {
        return updProgId;
    }

    public void setUpdProgId(String updProgId) {
        this.updProgId = updProgId;
    }

    @Transient
    private String empName;

    @Transient
    private String deptName;

    @Transient
    private String locName;

    @Transient
    private String shiftGrpDesc;

    public String getEmpName() {
        return empName;
    }

    public void setEmpName(String empName) {
        this.empName = empName;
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

    public String getShiftGrpDesc() {
        return shiftGrpDesc;
    }

    public void setShiftGrpDesc(String shiftGrpDesc) {
        this.shiftGrpDesc = shiftGrpDesc;
    }

    public String getShift1FromStr() {
        if (shift1From == null) return null;
        return new java.text.SimpleDateFormat("HH:mm").format(shift1From);
    }

    public void setShift1FromStr(String timeStr) {
        if (timeStr != null && !timeStr.trim().isEmpty()) {
            this.shift1From = parseTimeString(timeStr);
        }
    }

    public String getShift1ToStr() {
        if (shift1To == null) return null;
        return new java.text.SimpleDateFormat("HH:mm").format(shift1To);
    }

    public void setShift1ToStr(String timeStr) {
        if (timeStr != null && !timeStr.trim().isEmpty()) {
            this.shift1To = parseTimeString(timeStr);
        }
    }

    public String getShift2FromStr() {
        if (shift2From == null) return null;
        return new java.text.SimpleDateFormat("HH:mm").format(shift2From);
    }

    public void setShift2FromStr(String timeStr) {
        if (timeStr != null && !timeStr.trim().isEmpty()) {
            this.shift2From = parseTimeString(timeStr);
        } else {
            this.shift2From = null;
        }
    }

    public String getShift2ToStr() {
        if (shift2To == null) return null;
        return new java.text.SimpleDateFormat("HH:mm").format(shift2To);
    }

    public void setShift2ToStr(String timeStr) {
        if (timeStr != null && !timeStr.trim().isEmpty()) {
            this.shift2To = parseTimeString(timeStr);
        } else {
            this.shift2To = null;
        }
    }

    private Date parseTimeString(String timeStr) {
        if (timeStr == null || timeStr.trim().isEmpty()) return null;
        String clean = timeStr.trim();
        try {
            if (clean.length() == 5) {
                return new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss").parse("2026-01-01 " + clean + ":00");
            } else if (clean.length() == 8 && clean.indexOf('-') < 0) {
                return new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss").parse("2026-01-01 " + clean);
            } else {
                return new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm").parse(clean);
            }
        } catch (Exception e) {
            return null;
        }
    }

    // Aliases for compatibility
    public String getShiftCode() {
        return shiftId != null ? String.valueOf(shiftId) : null;
    }

    public String getShiftName() {
        return (shiftGrpDesc != null && !shiftGrpDesc.isEmpty()) ? shiftGrpDesc : "Shift #" + (shiftGrp != null ? shiftGrp : 1);
    }

    public String getInTime() {
        return getShift1FromStr();
    }

    public void setInTime(String inTime) {
        setShift1FromStr(inTime);
    }

    public String getOutTime() {
        return getShift1ToStr();
    }

    public void setOutTime(String outTime) {
        setShift1ToStr(outTime);
    }

    public String getShift2InTime() {
        return getShift2FromStr();
    }

    public void setShift2InTime(String shift2InTime) {
        setShift2FromStr(shift2InTime);
    }

    public String getShift2OutTime() {
        return getShift2ToStr();
    }

    public void setShift2OutTime(String shift2OutTime) {
        setShift2ToStr(shift2OutTime);
    }

    public Integer getGracePeriod() {
        return graceInTime;
    }

    public void setGracePeriod(Integer gracePeriod) {
        this.graceInTime = gracePeriod;
    }
}
