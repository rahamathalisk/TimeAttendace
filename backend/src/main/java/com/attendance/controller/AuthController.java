package com.attendance.controller;

import com.attendance.dto.*;
import com.attendance.security.AuthCookies;
import com.attendance.security.JwtAuthenticationFilter;
import com.attendance.security.LoginThrottle;
import jakarta.servlet.http.HttpServletRequest;
import com.attendance.security.UserPrincipal;
import com.attendance.service.AuthService;
import com.attendance.service.PasswordOtpService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    @Autowired
    private AuthService authService;

    @Autowired
    private LoginThrottle loginThrottle;

    @Autowired
    private AuthCookies authCookies;

    @Autowired
    private PasswordOtpService passwordOtp;

    public record OtpRequest(@NotBlank @Size(max = 50) String userId, boolean change, String language) {}
    public record OtpCompletion(@NotNull UUID challengeId, @NotBlank @Pattern(regexp = "[0-9]{6}") String code,
                                @Size(max = 256) String currentPassword, @NotBlank @Size(max = 256) String newPassword) {}

    @Value("${app.legacy-read-only:false}")
    private boolean legacyReadOnly;

    @Value("${app.shared-employee-changes:false}")
    private boolean sharedEmployeeChanges;

    @GetMapping("/capabilities")
    public Map<String, Boolean> capabilities() {
        return Map.of("accountChanges", !legacyReadOnly, "employeeMasterChanges", !legacyReadOnly || sharedEmployeeChanges,
                "employeeDeletionDeactivates", legacyReadOnly);
    }

    @PostMapping("/password-otp/request")
    public ResponseEntity<?> requestPasswordOtp(@Valid @RequestBody OtpRequest request, HttpServletRequest http) {
        try {
            UUID id = passwordOtp.request(request.userId(), request.change(), request.language(), http.getRemoteAddr());
            return ResponseEntity.accepted().body(Map.of("challengeId", id));
        } catch (ResponseStatusException ex) {
            return ResponseEntity.status(ex.getStatusCode()).body(Map.of("message", ex.getReason()));
        }
    }

    @PostMapping("/password-otp/complete")
    public ResponseEntity<?> completePasswordOtp(@Valid @RequestBody OtpCompletion request, HttpServletRequest http) {
        try {
            passwordOtp.complete(request.challengeId(), request.code(), request.currentPassword(),
                    request.newPassword(), http.getRemoteAddr());
            return ResponseEntity.noContent().build();
        } catch (ResponseStatusException ex) {
            return ResponseEntity.status(ex.getStatusCode()).body(Map.of("message", ex.getReason()));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        }
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody LoginRequest loginRequest, HttpServletRequest http) {
        String address = http.getRemoteAddr();
        String userId = loginRequest.getUserId();
        if (loginThrottle.isBlocked(userId, address)) {
            return ResponseEntity.status(429)
                    .body(Map.of("message", "Too many failed sign-in attempts. Try again in 15 minutes."));
        }
        try {
            JwtAuthResponse response = authService.authenticate(loginRequest);
            loginThrottle.recordSuccess(userId, address);
            String cookie = authCookies.issue(response.getAccessToken(), response.getExpiresAtMs());
            response.setAccessToken(null); // the token travels only in the HttpOnly cookie
            return ResponseEntity.ok().header(authCookies.headerName(), cookie).body(response);
        } catch (IllegalArgumentException ex) {
            loginThrottle.recordFailure(userId, address);
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        } catch (Exception ex) {
            return ResponseEntity.internalServerError().body(Map.of("message", "Sign-in is unavailable. Try again later."));
        }
    }

    @PostMapping("/register")
    public ResponseEntity<?> register(@RequestBody RegisterRequest request,
                                      @AuthenticationPrincipal UserPrincipal admin) {
        try {
            authService.register(request, admin.getUsername());
            return ResponseEntity.ok(Map.of("message", "User account created."));
        } catch (Exception ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        }
    }

    public record PasswordReset(String newPassword) {}
    public record PasswordChange(String currentPassword, String newPassword) {}

    @PutMapping("/profile/password")
    public ResponseEntity<?> changeOwnPassword(@RequestBody PasswordChange request,
            @AuthenticationPrincipal UserPrincipal user,
            @RequestAttribute(JwtAuthenticationFilter.SESSION_ID_ATTRIBUTE) String sessionId) {
        try {
            authService.changeOwnPassword(user.getUserId(), sessionId, request.currentPassword(), request.newPassword());
            return ResponseEntity.noContent().build();
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        }
    }

    @PutMapping("/users/{userId}/password")
    public ResponseEntity<?> resetPassword(@PathVariable String userId, @RequestBody PasswordReset request,
                                           @AuthenticationPrincipal UserPrincipal admin) {
        try {
            authService.resetPassword(userId, request.newPassword(), admin.getUsername());
            return ResponseEntity.ok(Map.of("message", "Password reset."));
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

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@AuthenticationPrincipal UserPrincipal user,
            @RequestAttribute(JwtAuthenticationFilter.SESSION_ID_ATTRIBUTE) String sessionId) {
        authService.logout(user.getUserId(), sessionId);
        return ResponseEntity.noContent().header(authCookies.headerName(), authCookies.clear()).build();
    }
}
