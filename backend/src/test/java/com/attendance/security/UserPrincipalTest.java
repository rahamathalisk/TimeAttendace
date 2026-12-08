package com.attendance.security;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class UserPrincipalTest {

    private static UserPrincipal user(Integer role, String empNo) {
        return new UserPrincipal("u1", empNo, "Test User", "x", role, "A");
    }

    @Test
    void missingOrUnknownRoleIsEmployeeScoped() {
        assertTrue(user(null, "E1").isEmployeeScoped());
        assertTrue(user(1, "E1").isEmployeeScoped());
        assertTrue(user(99, "E1").isEmployeeScoped());
    }

    @Test
    void adminAndManagerAreNotEmployeeScoped() {
        assertFalse(user(2, "E1").isEmployeeScoped());
        assertFalse(user(3, "E1").isEmployeeScoped());
        assertTrue(user(2, "E1").isAdminRole());
        assertFalse(user(3, "E1").isAdminRole());
        assertTrue(user(3, "E1").isManagerRole());
    }

    @Test
    void employeeCanOnlyAccessOwnRecord() {
        UserPrincipal employee = user(1, "E1");
        assertTrue(employee.canAccessEmployee("e1"));
        assertFalse(employee.canAccessEmployee("E2"));
        assertFalse(user(null, "").canAccessEmployee("E2"));
    }

    @Test
    void managerAndAdminCanAccessAnyEmployee() {
        assertTrue(user(2, "E1").canAccessEmployee("E2"));
        assertTrue(user(3, "E1").canAccessEmployee("E2"));
    }
}
