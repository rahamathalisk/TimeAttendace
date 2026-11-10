package com.attendance.dto;

public class ForgotPasswordRequest {
    private String userId;
    private String emailOrMobile;
    private String newPassword;

    public ForgotPasswordRequest() {}

    public ForgotPasswordRequest(String userId, String emailOrMobile, String newPassword) {
        this.userId = userId;
        this.emailOrMobile = emailOrMobile;
        this.newPassword = newPassword;
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public String getEmailOrMobile() {
        return emailOrMobile;
    }

    public void setEmailOrMobile(String emailOrMobile) {
        this.emailOrMobile = emailOrMobile;
    }

    public String getNewPassword() {
        return newPassword;
    }

    public void setNewPassword(String newPassword) {
        this.newPassword = newPassword;
    }
}
