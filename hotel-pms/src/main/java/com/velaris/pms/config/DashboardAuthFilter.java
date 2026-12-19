package com.velaris.pms.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * The staff dashboard (/dashboard/**) is used by people, so it asks for a user name and password
 * (HTTP Basic), not for the service API key that only n8n knows.
 * The port is bound to 127.0.0.1; on a real server this would need HTTPS and personal staff accounts.
 *
 * If no password is configured (local development in IntelliJ), the login is switched off
 * and a warning is logged at startup.
 */
@Component
public class DashboardAuthFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(DashboardAuthFilter.class);

    private final byte[] expected;   // "user:password"

    public DashboardAuthFilter(@Value("${hotel.dashboard.user:reception}") String user,
                               @Value("${hotel.dashboard.password:}") String password) {
        if (password.isBlank()) {
            this.expected = new byte[0];
            log.warn("hotel.dashboard.password is not set: dashboard login is DISABLED (development mode only)");
        } else {
            this.expected = (user + ":" + password).getBytes(StandardCharsets.UTF_8);
        }
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return expected.length == 0 || !request.getRequestURI().startsWith("/dashboard");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        byte[] sent = new byte[0];
        String header = request.getHeader("Authorization");
        if (header != null && header.regionMatches(true, 0, "Basic ", 0, 6)) {
            try {
                sent = Base64.getDecoder().decode(header.substring(6).trim());
            } catch (IllegalArgumentException e) {
                sent = new byte[0];
            }
        }
        // Constant-time comparison, as for the API key.
        if (!MessageDigest.isEqual(expected, sent)) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setHeader("WWW-Authenticate", "Basic realm=\"Velaris staff\", charset=\"UTF-8\"");
            response.setContentType("text/plain");
            response.setCharacterEncoding("UTF-8");
            response.getWriter().write("Login required");
            return;
        }
        chain.doFilter(request, response);
    }
}
