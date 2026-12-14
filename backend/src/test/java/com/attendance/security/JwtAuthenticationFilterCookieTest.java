package com.attendance.security;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;

class JwtAuthenticationFilterCookieTest {

    private final JwtAuthenticationFilter filter = new JwtAuthenticationFilter();

    private MockHttpServletResponse run(MockHttpServletRequest request) throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }

    @Test
    void cookieAuthenticatedWriteWithoutVerificationHeaderIsRejected() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/leave/apply");
        request.setCookies(new Cookie(AuthCookies.NAME, "some.jwt.value"));
        assertEquals(403, run(request).getStatus());
    }

    @Test
    void cookieReadWithoutHeaderIsNotRejectedByTheCsrfCheck() throws Exception {
        ReflectionTestUtils.setField(filter, "tokenProvider", new JwtTokenProvider());
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/leave/types");
        request.setCookies(new Cookie(AuthCookies.NAME, "garbage"));
        assertNotEquals(403, run(request).getStatus());
    }

    @Test
    void cookieIsIgnoredOnLoginEndpoint() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/login");
        request.setCookies(new Cookie(AuthCookies.NAME, "stale"));
        assertEquals(200, run(request).getStatus());
    }

    @Test
    void issuedCookieIsHttpOnlyAndCleared() {
        AuthCookies cookies = new AuthCookies(true, "Lax", "/portal/");
        String issued = cookies.issue("jwt", System.currentTimeMillis() + 60_000);
        assertTrue(issued.contains("HttpOnly"));
        assertTrue(issued.contains("Secure"));
        assertTrue(issued.contains("SameSite=Lax"));
        assertTrue(issued.contains("Path=/portal/"));
        assertTrue(cookies.clear().contains("Path=/portal/"));
        assertTrue(cookies.clear().contains("Max-Age=0"));
    }
}
