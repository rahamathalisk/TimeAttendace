package com.attendance.security;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.time.Duration;

/** Carries the JWT in an HttpOnly cookie so page scripts (and any XSS) cannot read it. */
@Component
public class AuthCookies {
    public static final String NAME = "ta_session";

    private final boolean secure;
    private final String sameSite;
    private final String path;

    public AuthCookies(@Value("${app.auth.cookie-secure:false}") boolean secure,
                       @Value("${app.auth.cookie-same-site:Lax}") String sameSite,
                       @Value("${app.auth.cookie-path:/}") String path) {
        this.secure = secure;
        this.sameSite = sameSite;
        this.path = path;
    }

    public String issue(String token, long expiresAtMs) {
        long seconds = Math.max(1, (expiresAtMs - System.currentTimeMillis()) / 1000);
        return build(token, Duration.ofSeconds(seconds)).toString();
    }

    public String clear() {
        return build("", Duration.ZERO).toString();
    }

    public String headerName() {
        return HttpHeaders.SET_COOKIE;
    }

    public static String read(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) return null;
        for (Cookie cookie : cookies) {
            if (NAME.equals(cookie.getName()) && cookie.getValue() != null && !cookie.getValue().isBlank()) {
                return cookie.getValue();
            }
        }
        return null;
    }

    private ResponseCookie build(String value, Duration maxAge) {
        return ResponseCookie.from(NAME, value)
                .httpOnly(true)
                .secure(secure)
                .sameSite(sameSite)
                .path(path)
                .maxAge(maxAge)
                .build();
    }
}
