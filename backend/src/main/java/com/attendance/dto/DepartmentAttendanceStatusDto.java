package com.attendance.dto;

public class DepartmentAttendanceStatusDto {
    private Integer deptCode;
    private String deptName;
    private long totalEmployees;
    private long presentCount;
    private long absentCount;
    private long onLeaveCount;
    private long outDutyCount;

    public DepartmentAttendanceStatusDto() {}

    public DepartmentAttendanceStatusDto(Integer deptCode, String deptName, long totalEmployees, long presentCount, long absentCount, long onLeaveCount, long outDutyCount) {
        this.deptCode = deptCode;
        this.deptName = deptName;
        this.totalEmployees = totalEmployees;
        this.presentCount = presentCount;
        this.absentCount = absentCount;
        this.onLeaveCount = onLeaveCount;
        this.outDutyCount = outDutyCount;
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

    public long getTotalEmployees() {
        return totalEmployees;
    }

    public void setTotalEmployees(long totalEmployees) {
        this.totalEmployees = totalEmployees;
    }

    public long getPresentCount() {
        return presentCount;
    }

    public void setPresentCount(long presentCount) {
        this.presentCount = presentCount;
    }

    public long getAbsentCount() {
        return absentCount;
    }

    public void setAbsentCount(long absentCount) {
        this.absentCount = absentCount;
    }

    public long getOnLeaveCount() {
        return onLeaveCount;
    }

    public void setOnLeaveCount(long onLeaveCount) {
        this.onLeaveCount = onLeaveCount;
    }

    public long getOutDutyCount() {
        return outDutyCount;
    }

    public void setOutDutyCount(long outDutyCount) {
        this.outDutyCount = outDutyCount;
    }
}
