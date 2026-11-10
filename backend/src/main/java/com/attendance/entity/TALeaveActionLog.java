package com.attendance.entity;

import jakarta.persistence.*;
import java.io.Serializable;
import java.util.Date;

@Entity
@Table(name = "ta_leave_action_log")
public class TALeaveActionLog implements Serializable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ACTION_ID")
    private Integer actionId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "LEAVE_APP_ID", nullable = false)
    private TALeaveApply leaveApply;

    @Column(name = "ACTION_TYPE", length = 20, nullable = false)
    private String actionType; // 'SUBMIT', 'APPROVE', 'REJECT', 'CANCEL'

    @Column(name = "ACTION_BY", length = 30, nullable = false)
    private String actionBy;

    @Column(name = "ACTION_BY_NAME", length = 100)
    private String actionByName;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "ACTION_DATE", nullable = false)
    private Date actionDate;

    @Column(name = "COMMENTS", length = 500)
    private String comments;

    public Integer getActionId() {
        return actionId;
    }

    public void setActionId(Integer actionId) {
        this.actionId = actionId;
    }

    public TALeaveApply getLeaveApply() {
        return leaveApply;
    }

    public void setLeaveApply(TALeaveApply leaveApply) {
        this.leaveApply = leaveApply;
    }

    public String getActionType() {
        return actionType;
    }

    public void setActionType(String actionType) {
        this.actionType = actionType;
    }

    public String getActionBy() {
        return actionBy;
    }

    public void setActionBy(String actionBy) {
        this.actionBy = actionBy;
    }

    public String getActionByName() {
        return actionByName;
    }

    public void setActionByName(String actionByName) {
        this.actionByName = actionByName;
    }

    public Date getActionDate() {
        return actionDate;
    }

    public void setActionDate(Date actionDate) {
        this.actionDate = actionDate;
    }

    public String getComments() {
        return comments;
    }

    public void setComments(String comments) {
        this.comments = comments;
    }
}
