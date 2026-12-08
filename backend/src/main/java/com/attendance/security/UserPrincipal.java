package com.attendance.security;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.Collections;

public class UserPrincipal implements UserDetails {

    private String userId;
    private String empNo;
    private String name;
    private String password;
    private Integer role;
    private String status;
    private Collection<? extends GrantedAuthority> authorities;

    /** True for ordinary employees, including accounts with a missing or unknown role (deny by default). */
    public boolean isEmployeeScoped() {
        return !isAdminRole() && !isManagerRole();
    }

    public boolean isAdminRole() {
        return Integer.valueOf(2).equals(role);
    }

    public boolean isManagerRole() {
        return Integer.valueOf(3).equals(role);
    }

    public boolean canAccessEmployee(String employeeNumber) {
        return Integer.valueOf(2).equals(role) || Integer.valueOf(3).equals(role)
                || (empNo != null && !empNo.isBlank() && empNo.equalsIgnoreCase(employeeNumber));
    }

    public UserPrincipal(String userId, String empNo, String name, String password, Integer role, String status) {
        this.userId = userId;
        this.empNo = empNo;
        this.name = name;
        this.password = password;
        this.role = role;
        this.status = status;

        String roleName = switch (role != null ? role : 1) {
            case 2 -> "ROLE_ADMIN";
            case 3 -> "ROLE_MANAGER";
            default -> "ROLE_EMPLOYEE";
        };
        this.authorities = Collections.singletonList(new SimpleGrantedAuthority(roleName));
    }

    public String getUserId() {
        return userId;
    }

    public String getEmpNo() {
        return empNo;
    }

    public String getName() {
        return name;
    }

    public Integer getRole() {
        return role;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return authorities;
    }

    @Override
    public String getPassword() {
        return password;
    }

    @Override
    public String getUsername() {
        return userId;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return !"D".equalsIgnoreCase(status);
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return "A".equalsIgnoreCase(status);
    }
}
