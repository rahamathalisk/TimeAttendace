package com.attendance.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;

@Embeddable
public class TAParameterId implements Serializable {

    @Column(name = "CNTRYCD")
    private Integer cntryCd = 1;

    @Column(name = "RECDID", length = 4)
    private String recdId;

    @Column(name = "PARMCD", length = 3)
    private String parmCd;

    public TAParameterId() {}

    public TAParameterId(Integer cntryCd, String recdId, String parmCd) {
        this.cntryCd = cntryCd;
        this.recdId = recdId;
        this.parmCd = parmCd;
    }

    public Integer getCntryCd() {
        return cntryCd;
    }

    public void setCntryCd(Integer cntryCd) {
        this.cntryCd = cntryCd;
    }

    public String getRecdId() {
        return recdId;
    }

    public void setRecdId(String recdId) {
        this.recdId = recdId;
    }

    public String getParmCd() {
        return parmCd;
    }

    public void setParmCd(String parmCd) {
        this.parmCd = parmCd;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        TAParameterId that = (TAParameterId) o;
        return Objects.equals(cntryCd, that.cntryCd) &&
               Objects.equals(recdId, that.recdId) &&
               Objects.equals(parmCd, that.parmCd);
    }

    @Override
    public int hashCode() {
        return Objects.hash(cntryCd, recdId, parmCd);
    }
}
