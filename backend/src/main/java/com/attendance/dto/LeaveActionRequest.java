package com.attendance.dto;

public class LeaveActionRequest {
    private String actionType; // 'APPROVE', 'REJECT', 'CANCEL'
    private String comments;

    public String getActionType() {
        return actionType;
    }

    public void setActionType(String actionType) {
        this.actionType = actionType;
    }

    public String getComments() {
        return comments;
    }

    public void setComments(String comments) {
        this.comments = comments;
    }
}
