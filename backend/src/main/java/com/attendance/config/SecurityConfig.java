package com.attendance.config;

import com.attendance.security.CustomUserDetailsService;
import com.attendance.security.JwtAuthenticationFilter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    @Autowired
    private CustomUserDetailsService customUserDetailsService;

    @Autowired
    private JwtAuthenticationFilter jwtAuthenticationFilter;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @org.springframework.beans.factory.annotation.Value("${app.cors.allowed-origins:http://localhost:4200}")
    private List<String> allowedOrigins;

    @org.springframework.beans.factory.annotation.Value("${app.legacy-read-only:false}")
    private boolean legacyReadOnly;

    @Bean
    public DaoAuthenticationProvider authenticationProvider() {
        DaoAuthenticationProvider authProvider = new DaoAuthenticationProvider();
        authProvider.setUserDetailsService(customUserDetailsService);
        authProvider.setPasswordEncoder(passwordEncoder);
        return authProvider;
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration authConfig) throws Exception {
        return authConfig.getAuthenticationManager();
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .cors(cors -> cors.configurationSource(corsConfigurationSource()))
            .csrf(csrf -> csrf.disable())
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint((request, response, authException) -> {
                    response.setStatus(jakarta.servlet.http.HttpServletResponse.SC_UNAUTHORIZED);
                    response.setContentType("application/json");
                    response.getWriter().write("{\"message\":\"Session expired or unauthorized. Please sign in again.\"}");
                })
                .accessDeniedHandler((request, response, accessDeniedException) -> {
                    response.setStatus(jakarta.servlet.http.HttpServletResponse.SC_FORBIDDEN);
                    response.setContentType("application/json");
                    response.getWriter().write("{\"message\":\"Access denied: insufficient role privileges.\"}");
                })
            )
            .authorizeHttpRequests(auth -> {
                if (legacyReadOnly) {
                    auth.requestMatchers("/api/auth/register", "/api/auth/profile/password", "/api/auth/users/*/password",
                            "/api/auth/password-otp/**").denyAll()
                        .requestMatchers(HttpMethod.PUT, "/api/auth/profile").denyAll()
                        .requestMatchers(HttpMethod.POST, "/api/masters/holidays").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/api/masters/holidays/*").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/api/masters/holidays/*").hasRole("ADMIN")
                        .requestMatchers("/api/attendance/outages", "/api/attendance/outages/**").hasRole("ADMIN")
                        .requestMatchers("/api/attendance/punch-corrections", "/api/attendance/punch-corrections/**").authenticated()
                        .requestMatchers(HttpMethod.POST, "/api/masters/**", "/api/attendance/**").denyAll()
                        .requestMatchers(HttpMethod.PUT, "/api/masters/**", "/api/attendance/**").denyAll()
                        .requestMatchers(HttpMethod.PATCH, "/api/masters/**", "/api/attendance/**").denyAll()
                        .requestMatchers(HttpMethod.DELETE, "/api/masters/**", "/api/attendance/**").denyAll();
                }
                auth.requestMatchers("/api/auth/login", "/api/auth/capabilities").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/auth/password-otp/request",
                        "/api/auth/password-otp/complete").permitAll()
                .requestMatchers("/api/auth/register", "/api/auth/validate-emp/**",
                        "/api/auth/users/*/password").hasRole("ADMIN")
                .requestMatchers("/api/audit-logs").hasRole("ADMIN")
                .requestMatchers("/api/auth/forgot-password", "/api/auth/change-password").denyAll()
                .requestMatchers("/api/public/**").permitAll()
                .requestMatchers("/favicon.ico", "/favicon.png", "/app-icon.png").permitAll()
                .requestMatchers("/error").permitAll()
                .requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
                .anyRequest().authenticated();
            });

        http.authenticationProvider(authenticationProvider());
        http.addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(allowedOrigins);
        configuration.setAllowedMethods(Arrays.asList("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(Arrays.asList("Authorization", "Content-Type", "X-Requested-With", "Accept"));
        configuration.setExposedHeaders(List.of("Authorization", "Content-Disposition"));
        configuration.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
