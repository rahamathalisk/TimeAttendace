package com.attendance.security;

import com.attendance.service.AuthSessionStore;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    public static final String SESSION_ID_ATTRIBUTE = "attendance.auth.sessionId";
    public static final String SESSION_IDLE_HEADER = "X-Session-Idle-Expiry";

    @Autowired
    private AuthSessionStore sessions;

    @Autowired
    private JwtTokenProvider tokenProvider;

    @Autowired
    private CustomUserDetailsService customUserDetailsService;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String jwt = getJwtFromRequest(request);
        boolean fromCookie = false;
        if (!StringUtils.hasText(jwt) && !request.getRequestURI().endsWith("/api/auth/login")) {
            jwt = AuthCookies.read(request);
            fromCookie = jwt != null;
        }
        // Cookies ride along on cross-site requests, so state-changing calls must prove they come from our script.
        if (fromCookie && isStateChanging(request.getMethod())
                && !"XMLHttpRequest".equals(request.getHeader("X-Requested-With"))) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setContentType("application/json");
            response.getWriter().write("{\"message\":\"Missing request verification header.\"}");
            return;
        }
        try {

            if (StringUtils.hasText(jwt)) {
                Claims claims = tokenProvider.getClaimsFromToken(jwt);
                String userId = claims.getSubject();
                String sessionId = claims.getId();
                if (Boolean.TRUE.equals(claims.get("idleSession", Boolean.class))
                        && claims.getIssuedAt() != null && claims.getExpiration() != null
                        && StringUtils.hasText(userId) && StringUtils.hasText(sessionId)) {
                    boolean polling = "GET".equals(request.getMethod()) && "true".equals(request.getParameter("background"));
                    long deadline = tokenProvider.sessionDeadline(claims);
                    long idleDeadline = polling ? sessions.currentDeadline(sessionId, userId, deadline)
                            : sessions.renew(sessionId, userId, deadline);
                    if (idleDeadline > 0) {
                        UserDetails userDetails = customUserDetailsService.loadUserByUsername(userId);
                        if (userDetails.isEnabled() && userDetails.isAccountNonLocked()) {
                            var authentication = new UsernamePasswordAuthenticationToken(userDetails, null, userDetails.getAuthorities());
                            authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                            SecurityContextHolder.getContext().setAuthentication(authentication);
                            request.setAttribute(SESSION_ID_ATTRIBUTE, sessionId);
                            response.setHeader(SESSION_IDLE_HEADER, sessionId + ":" + idleDeadline);
                        }
                    }
                }
            }
        } catch (JwtException | IllegalArgumentException | UsernameNotFoundException ex) {
            SecurityContextHolder.clearContext();
        }

        filterChain.doFilter(request, response);
    }

    private static boolean isStateChanging(String method) {
        return !("GET".equalsIgnoreCase(method) || "HEAD".equalsIgnoreCase(method) || "OPTIONS".equalsIgnoreCase(method));
    }

    private String getJwtFromRequest(HttpServletRequest request) {
        String bearerToken = request.getHeader("Authorization");
        if (StringUtils.hasText(bearerToken) && bearerToken.startsWith("Bearer ")) {
            return bearerToken.substring(7);
        }
        return null;
    }
}
