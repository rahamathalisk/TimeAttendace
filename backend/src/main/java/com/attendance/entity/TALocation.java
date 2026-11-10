package com.attendance.entity;

import jakarta.persistence.*;
import java.util.Date;

@Entity
@Table(name = "ta_location")
public class TALocation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "LocCode")
    private Integer locCode;

    @Column(name = "LocDesc", length = 100)
    private String locDesc;

    @Column(name = "LocDescA", length = 100)
    private String locDescA;

    @Column(name = "latitude", length = 45)
    private String latitude;

    @Column(name = "Longitude", length = 45)
    private String longitude;

    @Column(name = "radius")
    private Integer radius;

    @Column(name = "Cntrycd")
    private Integer cntryCd = 1;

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

    public Integer getLocCode() {
        return locCode;
    }

    public void setLocCode(Integer locCode) {
        this.locCode = locCode;
    }

    public String getLocDesc() {
        return locDesc;
    }

    public void setLocDesc(String locDesc) {
        this.locDesc = locDesc;
    }

    public String getLocName() {
        return locDesc;
    }

    public void setLocName(String locName) {
        this.locDesc = locName;
    }

    public String getLocDescA() {
        return locDescA;
    }

    public void setLocDescA(String locDescA) {
        this.locDescA = locDescA;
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

    public Integer getRadius() {
        return radius;
    }

    public void setRadius(Integer radius) {
        this.radius = radius;
    }

    public Integer getCntryCd() {
        return cntryCd;
    }

    public void setCntryCd(Integer cntryCd) {
        this.cntryCd = cntryCd;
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
