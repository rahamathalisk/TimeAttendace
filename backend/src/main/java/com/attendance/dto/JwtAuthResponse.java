package com.attendance.dto;

public class JwtAuthResponse {
    private String accessToken;
    private String tokenType = "Bearer";
    private String userId;
    private String empNo;
    private String name;
    private Integer role; // 2 = Admin, 3 = Manager, 1 = Employee
    private String roleName;
    private String sessionId;
    private Long expiresAtMs;
    private Long idleExpiresAtMs;

    public JwtAuthResponse() {}

    public JwtAuthResponse(String accessToken, String userId, String empNo, String name, Integer role) {
        this.accessToken = accessToken;
        this.userId = userId;
        this.empNo = empNo;
        this.name = name;
        this.role = role;
        this.roleName = switch (role != null ? role : 1) {
            case 2 -> "ADMIN";
            case 3 -> "MANAGER";
            default -> "EMPLOYEE";
        };
    }

    public String getAccessToken() {
        return accessToken;
    }

    public void setAccessToken(String accessToken) {
        this.accessToken = accessToken;
    }

    public String getTokenType() {
        return tokenType;
    }

    public void setTokenType(String tokenType) {
        this.tokenType = tokenType;
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public String getEmpNo() {
        return empNo;
    }

    public void setEmpNo(String empNo) {
        this.empNo = empNo;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Integer getRole() {
        return role;
    }

    public void setRole(Integer role) {
        this.role = role;
    }

    public String getRoleName() {
        return roleName;
    }

    public void setRoleName(String roleName) {
        this.roleName = roleName;
    }

    public String getSessionId() {
        return sessionId;
    }

    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }

    public Long getExpiresAtMs() {
        return expiresAtMs;
    }

    public void setExpiresAtMs(Long expiresAtMs) {
        this.expiresAtMs = expiresAtMs;
    }

    public Long getIdleExpiresAtMs() {
        return idleExpiresAtMs;
    }

    public void setIdleExpiresAtMs(Long idleExpiresAtMs) {
        this.idleExpiresAtMs = idleExpiresAtMs;
    }
}
