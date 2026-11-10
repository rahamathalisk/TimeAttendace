package com.attendance.entity;

import jakarta.persistence.*;
import java.io.Serializable;
import java.util.Date;

@Entity
@Table(name = "ta_time_attend_summry")
public class TATimeAttendSummry implements Serializable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "AttendSeq")
    private Integer attendSeq;

    @Column(name = "Cntrycd")
    private Integer cntryCd = 1;

    @Temporal(TemporalType.DATE)
    @Column(name = "TrntDate")
    private Date trntDate;

    @Column(name = "EmpNo", length = 10)
    private String empNo;

    @Column(name = "EmpSeq")
    private Integer empSeq;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "Time01ShiftFrom")
    private Date time01ShiftFrom;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "Time01ShiftTo")
    private Date time01ShiftTo;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "Time01InTime")
    private Date time01InTime;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "Time01OutTime")
    private Date time01OutTime;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "Time02ShiftFrom")
    private Date time02ShiftFrom;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "Time02ShiftTo")
    private Date time02ShiftTo;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "Time02InTime")
    private Date time02InTime;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "Time02OutTime")
    private Date time02OutTime;

    @Column(name = "GraceInTime")
    private Integer graceInTime;

    @Column(name = "GraceOutTime")
    private Integer graceOutTime;

    @Column(name = "TotWorkHours")
    private Integer totWorkHours;

    @Column(name = "TotAttendHours")
    private Integer totAttendHours;

    @Column(name = "PermissionHours")
    private Integer permissionHours;

    @Column(name = "OutDutyHours")
    private Integer outDutyHours;

    @Column(name = "Time01AttendHours")
    private Integer time01AttendHours;

    @Column(name = "Time02AttendHours")
    private Integer time02AttendHours;

    @Column(name = "LeaveCode", length = 10)
    private String leaveCode;

    @Column(name = "LeaveHours")
    private Integer leaveHours;

    @Temporal(TemporalType.DATE)
    @Column(name = "CreDate")
    private Date creDate;

    @Column(name = "CreBy", length = 25)
    private String creBy;

    @Temporal(TemporalType.DATE)
    @Column(name = "Upddate")
    private Date updDate;

    @Column(name = "UpdDby", length = 25)
    private String updDby;

    public Integer getAttendSeq() {
        return attendSeq;
    }

    public void setAttendSeq(Integer attendSeq) {
        this.attendSeq = attendSeq;
    }

    public Integer getCntryCd() {
        return cntryCd;
    }

    public void setCntryCd(Integer cntryCd) {
        this.cntryCd = cntryCd;
    }

    public Date getTrntDate() {
        return trntDate;
    }

    public void setTrntDate(Date trntDate) {
        this.trntDate = trntDate;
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

    public Date getTime01ShiftFrom() {
        return time01ShiftFrom;
    }

    public void setTime01ShiftFrom(Date time01ShiftFrom) {
        this.time01ShiftFrom = time01ShiftFrom;
    }

    public Date getTime01ShiftTo() {
        return time01ShiftTo;
    }

    public void setTime01ShiftTo(Date time01ShiftTo) {
        this.time01ShiftTo = time01ShiftTo;
    }

    public Date getTime01InTime() {
        return time01InTime;
    }

    public void setTime01InTime(Date time01InTime) {
        this.time01InTime = time01InTime;
    }

    public Date getTime01OutTime() {
        return time01OutTime;
    }

    public void setTime01OutTime(Date time01OutTime) {
        this.time01OutTime = time01OutTime;
    }

    public Date getTime02ShiftFrom() {
        return time02ShiftFrom;
    }

    public void setTime02ShiftFrom(Date time02ShiftFrom) {
        this.time02ShiftFrom = time02ShiftFrom;
    }

    public Date getTime02ShiftTo() {
        return time02ShiftTo;
    }

    public void setTime02ShiftTo(Date time02ShiftTo) {
        this.time02ShiftTo = time02ShiftTo;
    }

    public Date getTime02InTime() {
        return time02InTime;
    }

    public void setTime02InTime(Date time02InTime) {
        this.time02InTime = time02InTime;
    }

    public Date getTime02OutTime() {
        return time02OutTime;
    }

    public void setTime02OutTime(Date time02OutTime) {
        this.time02OutTime = time02OutTime;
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

    public Integer getTotWorkHours() {
        return totWorkHours;
    }

    public void setTotWorkHours(Integer totWorkHours) {
        this.totWorkHours = totWorkHours;
    }

    public Integer getTotAttendHours() {
        return totAttendHours;
    }

    public void setTotAttendHours(Integer totAttendHours) {
        this.totAttendHours = totAttendHours;
    }

    public Integer getPermissionHours() {
        return permissionHours;
    }

    public void setPermissionHours(Integer permissionHours) {
        this.permissionHours = permissionHours;
    }

    public Integer getOutDutyHours() {
        return outDutyHours;
    }

    public void setOutDutyHours(Integer outDutyHours) {
        this.outDutyHours = outDutyHours;
    }

    public Integer getTime01AttendHours() {
        return time01AttendHours;
    }

    public void setTime01AttendHours(Integer time01AttendHours) {
        this.time01AttendHours = time01AttendHours;
    }

    public Integer getTime02AttendHours() {
        return time02AttendHours;
    }

    public void setTime02AttendHours(Integer time02AttendHours) {
        this.time02AttendHours = time02AttendHours;
    }

    public String getLeaveCode() {
        return leaveCode;
    }

    public void setLeaveCode(String leaveCode) {
        this.leaveCode = leaveCode;
    }

    public Integer getLeaveHours() {
        return leaveHours;
    }

    public void setLeaveHours(Integer leaveHours) {
        this.leaveHours = leaveHours;
    }

    public Date getCreDate() {
        return creDate;
    }

    public void setCreDate(Date creDate) {
        this.creDate = creDate;
    }

    public String getCreBy() {
        return creBy;
    }

    public void setCreBy(String creBy) {
        this.creBy = creBy;
    }

    public Date getUpdDate() {
        return updDate;
    }

    public void setUpdDate(Date updDate) {
        this.updDate = updDate;
    }

    public String getUpdDby() {
        return updDby;
    }

    public void setUpdDby(String updDby) {
        this.updDby = updDby;
    }
}
