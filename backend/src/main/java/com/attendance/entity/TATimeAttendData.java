package com.attendance.entity;

import jakarta.persistence.*;
import java.io.Serializable;
import java.util.Date;

@Entity
@Table(name = "ta_time_attend_data")
public class TATimeAttendData implements Serializable {

    @EmbeddedId
    private TATimeAttendDataId id;

    @Column(name = "CNTRYCD")
    private Integer cntryCd = 1;

    @Column(name = "COMPCD")
    private Integer compCd = 1;

    @Column(name = "EMPNO", length = 8)
    private String empNo;

    @Column(name = "TASTATUS", length = 1, nullable = false)
    private String taStatus = "A";

    @Column(name = "TA_SHIFT_CODE", length = 3)
    private String taShiftCode;

    @Column(name = "MOB_DEVICE_ID", length = 255)
    private String mobDeviceId;

    @Column(name = "LATITUDE", length = 20)
    private String latitude;

    @Column(name = "LONGITUDE", length = 20)
    private String longitude;

    @Column(name = "FINGER_ID", length = 100)
    private String fingerId;

    @Column(name = "SHOP")
    private Integer shop;

    @Column(name = "LOCATION")
    private Integer location;

    @Column(name = "GEO_LOCATION", length = 1000)
    private String geoLocation;

    @Column(name = "GEO_LOC_ADD", length = 1000)
    private String geoLocationAddress;

    @Column(name = "SHOP_NAME", length = 500)
    private String shopName;

    @Column(name = "LOCATION_NAME", length = 500)
    private String locationName;

    @Column(name = "REMARKS", length = 500)
    private String remarks;

    @Column(name = "AUTH_TYPE", length = 15)
    private String authType;

    @Column(name = "CRE_BY", length = 15)
    private String creBy;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "CRE_DT")
    private Date creDt;

    @Column(name = "UPD_BY", length = 15)
    private String updBy;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "UPD_DT")
    private Date updDt;

    public TATimeAttendDataId getId() {
        return id;
    }

    public void setId(TATimeAttendDataId id) {
        this.id = id;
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

    public String getEmpNo() {
        return empNo;
    }

    public void setEmpNo(String empNo) {
        this.empNo = empNo;
    }

    public String getTaStatus() {
        return taStatus;
    }

    public void setTaStatus(String taStatus) {
        this.taStatus = taStatus;
    }

    public String getTaShiftCode() {
        return taShiftCode;
    }

    public void setTaShiftCode(String taShiftCode) {
        this.taShiftCode = taShiftCode;
    }

    public String getMobDeviceId() {
        return mobDeviceId;
    }

    public void setMobDeviceId(String mobDeviceId) {
        this.mobDeviceId = mobDeviceId;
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

    public String getFingerId() {
        return fingerId;
    }

    public void setFingerId(String fingerId) {
        this.fingerId = fingerId;
    }

    public Integer getShop() {
        return shop;
    }

    public void setShop(Integer shop) {
        this.shop = shop;
    }

    public Integer getLocation() {
        return location;
    }

    public void setLocation(Integer location) {
        this.location = location;
    }

    public String getGeoLocation() {
        return geoLocation;
    }

    public void setGeoLocation(String geoLocation) {
        this.geoLocation = geoLocation;
    }

    public String getGeoLocationAddress() {
        return geoLocationAddress;
    }

    public void setGeoLocationAddress(String geoLocationAddress) {
        this.geoLocationAddress = geoLocationAddress;
    }

    public String getShopName() {
        return shopName;
    }

    public void setShopName(String shopName) {
        this.shopName = shopName;
    }

    public String getLocationName() {
        return locationName;
    }

    public void setLocationName(String locationName) {
        this.locationName = locationName;
    }

    public String getRemarks() {
        return remarks;
    }

    public void setRemarks(String remarks) {
        this.remarks = remarks;
    }

    public String getAuthType() {
        return authType;
    }

    public void setAuthType(String authType) {
        this.authType = authType;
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
