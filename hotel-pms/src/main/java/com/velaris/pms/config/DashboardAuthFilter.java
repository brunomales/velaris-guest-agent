package com.velaris.pms.config;

import java.io.IOException;
import java.util.Set;

import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.velaris.pms.dashboard.StaffLogin;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/**
 * The staff dashboard (/dashboard/**) needs a signed-in session. Pages without one go to the login page,
 * API calls get 401. The login page itself, its styles and the login call are open.
 * If no password is configured (local development), the dashboard is open and a warning is logged.
 */
@Component
public class DashboardAuthFilter extends OncePerRequestFilter {

    public static final String SESSION_USER = "velaris.staff";
    private static final Set<String> OPEN = Set.of(
            "/dashboard/login.html", "/dashboard/login.js", "/dashboard/dashboard.css", "/dashboard/api/login");

    private final StaffLogin staffLogin;

    public DashboardAuthFilter(StaffLogin staffLogin) {
        this.staffLogin = staffLogin;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String uri = request.getRequestURI();
        return !staffLogin.enabled() || !uri.startsWith("/dashboard") || OPEN.contains(uri);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        HttpSession session = request.getSession(false);
        if (session != null && session.getAttribute(SESSION_USER) != null) {
            chain.doFilter(request, response);
            return;
        }
        if (request.getRequestURI().startsWith("/dashboard/api/")) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType("application/json");
            response.setCharacterEncoding("UTF-8");
            response.getWriter().write("{\"error\":\"LOGIN_REQUIRED\",\"message\":\"Please sign in\"}");
            return;
        }
        response.sendRedirect("/dashboard/login.html");
    }
}
