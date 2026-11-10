package com.attendance.entity;

import jakarta.persistence.*;
import java.util.Date;

@Entity
@Table(name = "ta_office_loc_pins")
public class TAOfficeLocPins {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID")
    private Integer id;

    @Column(name = "DEPTNO")
    private Integer deptNo;

    @Column(name = "GATE")
    private Integer gate;

    @Column(name = "LATITUDE", length = 30)
    private String latitude;

    @Column(name = "LONGITUDE", length = 30)
    private String longitude;

    @Column(name = "RADIUS", length = 30)
    private String radius;

    @Column(name = "STATUS", length = 1)
    private String status = "A";

    @Column(name = "LOCATION")
    private Integer location;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "CREDATE")
    private Date creDate;

    @Column(name = "CREBY", length = 15)
    private String creBy;

    @Temporal(TemporalType.DATE)
    @Column(name = "UPDDATE")
    private Date updDate;

    @Column(name = "UPDBY", length = 15)
    private String updBy;

    @Column(name = "CNTRYCD")
    private Integer cntryCd = 1;

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public Integer getDeptNo() {
        return deptNo;
    }

    public void setDeptNo(Integer deptNo) {
        this.deptNo = deptNo;
    }

    public Integer getGate() {
        return gate;
    }

    public void setGate(Integer gate) {
        this.gate = gate;
    }

    public String getLatitude() {
        return latitude;
    }

    public void setLatitude(String latitude) {
        this.latitude = latitude;
    }

    public String getLongitude() {
        return longitude;
    }

    public void setLongitude(String longitude) {
        this.longitude = longitude;
    }

    public String getRadius() {
        return radius;
    }

    public void setRadius(String radius) {
        this.radius = radius;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Integer getLocation() {
        return location;
    }

    public void setLocation(Integer location) {
        this.location = location;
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

    public String getUpdBy() {
        return updBy;
    }

    public void setUpdBy(String updBy) {
        this.updBy = updBy;
    }

    public Integer getCntryCd() {
        return cntryCd;
    }

    public void setCntryCd(Integer cntryCd) {
        this.cntryCd = cntryCd;
    }

    public Integer getPinId() {
        return id;
    }

    public void setPinId(Integer pinId) {
        this.id = pinId;
    }

    public Integer getLocCode() {
        return location;
    }

    public void setLocCode(Integer locCode) {
        this.location = locCode;
    }

    public Integer getDeptCode() {
        return deptNo;
    }

    public void setDeptCode(Integer deptCode) {
        this.deptNo = deptCode;
    }

    public String getRadiusMeters() {
        return radius;
    }

    public void setRadiusMeters(String radiusMeters) {
        this.radius = radiusMeters;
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

    public String getLocDescription() {
        if (locName != null && deptName != null) {
            return locName + " - " + deptName + (gate != null ? " (Gate " + gate + ")" : "");
        } else if (locName != null) {
            return locName + (gate != null ? " (Gate " + gate + ")" : "");
        }
        return "Office Geo-Fence" + (gate != null ? " Gate " + gate : "");
    }
}
