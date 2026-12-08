package com.attendance.security;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LoginThrottleTest {

    @Test
    void blocksAfterFiveFailures() {
        LoginThrottle throttle = new LoginThrottle();
        for (int i = 0; i < 4; i++) {
            throttle.recordFailure("User1", "10.0.0.1");
            assertFalse(throttle.isBlocked("user1", "10.0.0.1"));
        }
        throttle.recordFailure("USER1", "10.0.0.1");
        assertTrue(throttle.isBlocked("user1", "10.0.0.1"));
    }

    @Test
    void failuresAreTrackedPerUserAndAddress() {
        LoginThrottle throttle = new LoginThrottle();
        for (int i = 0; i < 5; i++) throttle.recordFailure("user1", "10.0.0.1");
        assertFalse(throttle.isBlocked("user2", "10.0.0.1"));
        assertFalse(throttle.isBlocked("user1", "10.0.0.2"));
    }

    @Test
    void successClearsFailures() {
        LoginThrottle throttle = new LoginThrottle();
        for (int i = 0; i < 5; i++) throttle.recordFailure("user1", "10.0.0.1");
        throttle.recordSuccess("user1", "10.0.0.1");
        assertFalse(throttle.isBlocked("user1", "10.0.0.1"));
    }
}
