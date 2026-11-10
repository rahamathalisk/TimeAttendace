package com.attendance.entity;

import jakarta.persistence.*;
import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;

@Entity
@Table(name = "ta_paramtr")
public class TAParameter implements Serializable {

    @EmbeddedId
    private TAParameterId id;

    @Column(name = "SHT_DESC", length = 20)
    private String shtDesc;

    @Column(name = "LNG_DESC", length = 250)
    private String lngDesc;

    @Column(name = "LNG_DESC1", length = 40)
    private String lngDesc1;

    @Column(name = "NUMBER1")
    private BigDecimal number1;

    @Column(name = "NUMBER2")
    private BigDecimal number2;

    @Column(name = "NUMBER3")
    private BigDecimal number3;

    @Column(name = "NUMBER4")
    private BigDecimal number4;

    @Column(name = "STRING1", length = 40)
    private String string1;

    @Column(name = "STRING2", length = 40)
    private String string2;

    @Column(name = "STRING3", length = 40)
    private String string3;

    @Column(name = "STRING4", length = 40)
    private String string4;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "DATE1")
    private Date date1;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "DATE2")
    private Date date2;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "DATE3")
    private Date date3;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "DATE4")
    private Date date4;

    @Column(name = "STATUS", length = 1)
    private String status = "A";

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "CRE_DT")
    private Date creDt;

    @Column(name = "CRE_BY", length = 15)
    private String creBy;

    @Column(name = "CRE_IP", length = 15)
    private String creIp;

    @Column(name = "PGMID", length = 15)
    private String pgmId;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "UPD_DT")
    private Date updDt;

    @Column(name = "UPD_BY", length = 15)
    private String updBy;

    @Column(name = "UPD_IP", length = 15)
    private String updIp;

    @Column(name = "UPGMID", length = 15)
    private String upgmId;

    public TAParameterId getId() {
        return id;
    }

    public void setId(TAParameterId id) {
        this.id = id;
    }

    public String getShtDesc() {
        return shtDesc;
    }

    public void setShtDesc(String shtDesc) {
        this.shtDesc = shtDesc;
    }

    public String getLngDesc() {
        return lngDesc;
    }

    public void setLngDesc(String lngDesc) {
        this.lngDesc = lngDesc;
    }

    public String getLngDesc1() {
        return lngDesc1;
    }

    public void setLngDesc1(String lngDesc1) {
        this.lngDesc1 = lngDesc1;
    }

    public BigDecimal getNumber1() {
        return number1;
    }

    public void setNumber1(BigDecimal number1) {
        this.number1 = number1;
    }

    public BigDecimal getNumber2() {
        return number2;
    }

    public void setNumber2(BigDecimal number2) {
        this.number2 = number2;
    }

    public BigDecimal getNumber3() {
        return number3;
    }

    public void setNumber3(BigDecimal number3) {
        this.number3 = number3;
    }

    public BigDecimal getNumber4() {
        return number4;
    }

    public void setNumber4(BigDecimal number4) {
        this.number4 = number4;
    }

    public String getString1() {
        return string1;
    }

    public void setString1(String string1) {
        this.string1 = string1;
    }

    public String getString2() {
        return string2;
    }

    public void setString2(String string2) {
        this.string2 = string2;
    }

    public String getString3() {
        return string3;
    }

    public void setString3(String string3) {
        this.string3 = string3;
    }

    public String getString4() {
        return string4;
    }

    public void setString4(String string4) {
        this.string4 = string4;
    }

    public Date getDate1() {
        return date1;
    }

    public void setDate1(Date date1) {
        this.date1 = date1;
    }

    public Date getDate2() {
        return date2;
    }

    public void setDate2(Date date2) {
        this.date2 = date2;
    }

    public Date getDate3() {
        return date3;
    }

    public void setDate3(Date date3) {
        this.date3 = date3;
    }

    public Date getDate4() {
        return date4;
    }

    public void setDate4(Date date4) {
        this.date4 = date4;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Date getCreDt() {
        return creDt;
    }

    public void setCreDt(Date creDt) {
        this.creDt = creDt;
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

    public String getPgmId() {
        return pgmId;
    }

    public void setPgmId(String pgmId) {
        this.pgmId = pgmId;
    }

    public Date getUpdDt() {
        return updDt;
    }

    public void setUpdDt(Date updDt) {
        this.updDt = updDt;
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

    public String getUpgmId() {
        return upgmId;
    }

    public void setUpgmId(String upgmId) {
        this.upgmId = upgmId;
    }

    public String getRecdId() {
        return id != null ? id.getRecdId() : null;
    }

    public void setRecdId(String recdId) {
        if (this.id == null) this.id = new TAParameterId();
        this.id.setRecdId(recdId);
    }

    public String getParmCd() {
        return id != null ? id.getParmCd() : null;
    }

    public void setParmCd(String parmCd) {
        if (this.id == null) this.id = new TAParameterId();
        this.id.setParmCd(parmCd);
    }

    public Integer getCntryCd() {
        return id != null ? id.getCntryCd() : 1;
    }

    public void setCntryCd(Integer cntryCd) {
        if (this.id == null) this.id = new TAParameterId();
        this.id.setCntryCd(cntryCd);
    }

    public String getParaType() {
        return getRecdId();
    }

    public void setParaType(String paraType) {
        setRecdId(paraType);
    }

    public String getParaCode() {
        return getParmCd();
    }

    public void setParaCode(String paraCode) {
        setParmCd(paraCode);
    }

    public String getParaDesc() {
        return lngDesc;
    }

    public void setParaDesc(String paraDesc) {
        this.lngDesc = paraDesc;
    }

    public String getParaDescAr() {
        return lngDesc1;
    }

    public void setParaDescAr(String paraDescAr) {
        this.lngDesc1 = paraDescAr;
    }

    public String getShortDescE() {
        return shtDesc;
    }

    public void setShortDescE(String shortDescE) {
        this.shtDesc = shortDescE;
    }

    public String getDescE() {
        return lngDesc;
    }

    public void setDescE(String descE) {
        this.lngDesc = descE;
    }

    public String getDescA() {
        return lngDesc1;
    }

    public void setDescA(String descA) {
        this.lngDesc1 = descA;
    }

    public String getDate1Str() {
        if (date1 == null) return null;
        return new java.text.SimpleDateFormat("HH:mm").format(date1);
    }

    public void setDate1Str(String s) {
        this.date1 = parseFlexDate(s);
    }

    public String getDate2Str() {
        if (date2 == null) return null;
        return new java.text.SimpleDateFormat("HH:mm").format(date2);
    }

    public void setDate2Str(String s) {
        this.date2 = parseFlexDate(s);
    }

    public String getDate3Str() {
        if (date3 == null) return null;
        return new java.text.SimpleDateFormat("HH:mm").format(date3);
    }

    public void setDate3Str(String s) {
        this.date3 = parseFlexDate(s);
    }

    public String getDate4Str() {
        if (date4 == null) return null;
        return new java.text.SimpleDateFormat("HH:mm").format(date4);
    }

    public void setDate4Str(String s) {
        this.date4 = parseFlexDate(s);
    }

    private Date parseFlexDate(String s) {
        if (s == null || s.trim().isEmpty()) return null;
        String clean = s.trim();
        try {
            if (clean.length() == 5) {
                return new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss").parse("2026-01-01 " + clean + ":00");
            } else if (clean.length() == 10) {
                return new java.text.SimpleDateFormat("yyyy-MM-dd").parse(clean);
            } else {
                return new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss").parse(clean);
            }
        } catch (Exception e) {
            return null;
        }
    }
}
