package com.velaris.pms.dashboard;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.velaris.pms.config.DashboardAuthFilter;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

/** Sign in, sign out and "who am I" for the dashboard page. The session cookie is HttpOnly and SameSite=Strict. */
@RestController
public class LoginController {

    private final StaffLogin staffLogin;

    public LoginController(StaffLogin staffLogin) {
        this.staffLogin = staffLogin;
    }

    @PostMapping("/dashboard/api/login")
    public Map<String, String> login(@RequestBody LoginBody body, HttpServletRequest request) {
        String user = staffLogin.login(request.getRemoteAddr(), body.user(), body.password());
        HttpSession old = request.getSession(false);
        if (old != null) {
            old.invalidate();   // a new session after login (no session fixation)
        }
        request.getSession(true).setAttribute(DashboardAuthFilter.SESSION_USER, user);
        return Map.of("user", user);
    }

    @PostMapping("/dashboard/api/logout")
    public ResponseEntity<Void> logout(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        return ResponseEntity.noContent().build();
    }

    /** Who is signed in (the filter has already checked the session). */
    @GetMapping("/dashboard/api/me")
    public Map<String, Object> me(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        Object user = session == null ? null : session.getAttribute(DashboardAuthFilter.SESSION_USER);
        return Map.of("user", user != null ? user : "developer", "loginEnabled", staffLogin.enabled());
    }

    public record LoginBody(String user, String password) {
    }
}
