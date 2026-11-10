package com.attendance.controller;

import com.attendance.dto.*;
import com.attendance.security.UserPrincipal;
import com.attendance.service.AuthService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    @Autowired
    private AuthService authService;

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody LoginRequest loginRequest) {
        try {
            JwtAuthResponse response = authService.authenticate(loginRequest);
            return ResponseEntity.ok(response);
        } catch (Exception ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        }
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<?> forgotPassword(@RequestBody ForgotPasswordRequest request) {
        try {
            authService.forgotPassword(request);
            return ResponseEntity.ok(Map.of("message", "Password reset successfully! You can now sign in with your new password."));
        } catch (Exception ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        }
    }

    @PostMapping("/register")
    public ResponseEntity<?> register(@RequestBody RegisterRequest request) {
        try {
            authService.register(request);
            return ResponseEntity.ok(Map.of("message", "Account registered successfully! You can now sign in with your Employee No and password."));
        } catch (Exception ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        }
    }

    @PostMapping("/change-password")
    public ResponseEntity<?> changePassword(
            @AuthenticationPrincipal UserPrincipal userPrincipal,
            @RequestBody ChangePasswordRequest request) {
        String targetUserId = (userPrincipal != null && userPrincipal.getUserId() != null)
                ? userPrincipal.getUserId()
                : request.getUserId();
        if (targetUserId == null || targetUserId.trim().isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("message", "User ID / Employee No is required"));
        }
        try {
            authService.changePassword(targetUserId, request);
            return ResponseEntity.ok(Map.of("message", "Password changed successfully!"));
        } catch (Exception ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        }
    }

    @GetMapping("/validate-emp/{empNo}")
    public ResponseEntity<?> validateEmployeeForRegistration(@PathVariable String empNo) {
        return ResponseEntity.ok(authService.validateEmployeeForRegistration(empNo));
    }

    @GetMapping("/me")
    public ResponseEntity<?> getCurrentUser(@AuthenticationPrincipal UserPrincipal userPrincipal) {
        if (userPrincipal == null) {
            return ResponseEntity.status(401).body(Map.of("message", "Not authenticated"));
        }
        try {
            JwtAuthResponse session = authService.getCurrentSession(userPrincipal.getUserId());
            return ResponseEntity.ok(session);
        } catch (Exception ex) {
            return ResponseEntity.status(401).body(Map.of("message", ex.getMessage()));
        }
    }
}
