package com.attendance.dto;

import java.math.BigDecimal;
import java.util.Date;

public class LeaveApplyRequest {
    private String empNo;
    private Integer leaveTypeId;
    private Date fromDate;
    private Date toDate;
    private BigDecimal totalDays;
    private String isHalfDay = "N";
    private String halfDayPeriod;
    private String reason;
    private String contactAddress;
    private String contactPhone;
    private Integer extensionOf;
    private boolean travellingAbroad;
    private String contactEmail;
    private String contactMobile;
    private String delegateEmpNo;
    private String comments;

    public Integer getExtensionOf() { return extensionOf; }
    public void setExtensionOf(Integer extensionOf) { this.extensionOf = extensionOf; }
    public boolean isTravellingAbroad() { return travellingAbroad; }
    public void setTravellingAbroad(boolean travellingAbroad) { this.travellingAbroad = travellingAbroad; }
    public String getContactEmail() { return contactEmail; }
    public void setContactEmail(String contactEmail) { this.contactEmail = contactEmail; }
    public String getContactMobile() { return contactMobile; }
    public void setContactMobile(String contactMobile) { this.contactMobile = contactMobile; }
    public String getDelegateEmpNo() { return delegateEmpNo; }
    public void setDelegateEmpNo(String delegateEmpNo) { this.delegateEmpNo = delegateEmpNo; }
    public String getComments() { return comments; }
    public void setComments(String comments) { this.comments = comments; }

    public String getEmpNo() {
        return empNo;
    }

    public void setEmpNo(String empNo) {
        this.empNo = empNo;
    }

    public Integer getLeaveTypeId() {
        return leaveTypeId;
    }

    public void setLeaveTypeId(Integer leaveTypeId) {
        this.leaveTypeId = leaveTypeId;
    }

    public Date getFromDate() {
        return fromDate;
    }

    public void setFromDate(Date fromDate) {
        this.fromDate = fromDate;
    }

    public Date getToDate() {
        return toDate;
    }

    public void setToDate(Date toDate) {
        this.toDate = toDate;
    }

    public BigDecimal getTotalDays() {
        return totalDays;
    }

    public void setTotalDays(BigDecimal totalDays) {
        this.totalDays = totalDays;
    }

    public String getIsHalfDay() {
        return isHalfDay;
    }

    public void setIsHalfDay(String isHalfDay) {
        this.isHalfDay = isHalfDay;
    }

    public String getHalfDayPeriod() {
        return halfDayPeriod;
    }

    public void setHalfDayPeriod(String halfDayPeriod) {
        this.halfDayPeriod = halfDayPeriod;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public String getContactAddress() {
        return contactAddress;
    }

    public void setContactAddress(String contactAddress) {
        this.contactAddress = contactAddress;
    }

    public String getContactPhone() {
        return contactPhone;
    }

    public void setContactPhone(String contactPhone) {
        this.contactPhone = contactPhone;
    }
}
