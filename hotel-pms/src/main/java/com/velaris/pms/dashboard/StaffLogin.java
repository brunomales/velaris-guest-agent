package com.velaris.pms.dashboard;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.velaris.pms.service.BusinessRuleException;

import org.springframework.http.HttpStatus;

/**
 * Login for the staff dashboard (one account from .env, checked in constant time).
 * After 5 wrong passwords from the same address within 15 minutes, further attempts are refused for a while.
 * On a real hotel system this would be the hotel's own sign-in (personal accounts, hashed passwords).
 */
@Component
public class StaffLogin {

    private static final Logger log = LoggerFactory.getLogger(StaffLogin.class);
    static final int MAX_FAILURES = 5;
    static final Duration WINDOW = Duration.ofMinutes(15);

    private final String user;
    private final byte[] password;
    private final Clock clock;
    private final Map<String, Deque<Instant>> failures = new ConcurrentHashMap<>();

    public StaffLogin(@Value("${hotel.dashboard.user:reception}") String user,
                      @Value("${hotel.dashboard.password:}") String password,
                      Clock clock) {
        this.user = user;
        this.password = password.getBytes(StandardCharsets.UTF_8);
        this.clock = clock;
        if (password.isBlank()) {
            log.warn("hotel.dashboard.password is not set: dashboard login is DISABLED (development mode only)");
        }
    }

    /** No password configured = development mode, no login needed. */
    public boolean enabled() {
        return password.length > 0;
    }

    public String user() {
        return user;
    }

    /** Returns the user name, or throws WRONG_LOGIN / TOO_MANY_ATTEMPTS. */
    public String login(String address, String name, String pass) {
        Instant now = Instant.now(clock);
        Deque<Instant> recent = failures.computeIfAbsent(address == null ? "?" : address, a -> new ArrayDeque<>());
        synchronized (recent) {
            while (!recent.isEmpty() && recent.peekFirst().isBefore(now.minus(WINDOW))) {
                recent.pollFirst();
            }
            if (recent.size() >= MAX_FAILURES) {
                throw new BusinessRuleException(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_ATTEMPTS",
                        "Too many wrong attempts. Please wait 15 minutes.");
            }
            boolean nameOk = MessageDigest.isEqual(user.getBytes(StandardCharsets.UTF_8),
                    (name == null ? "" : name.trim()).getBytes(StandardCharsets.UTF_8));
            boolean passOk = MessageDigest.isEqual(password,
                    (pass == null ? "" : pass).getBytes(StandardCharsets.UTF_8));
            if (!enabled() || !(nameOk & passOk)) {   // & on purpose: always check both
                recent.addLast(now);
                throw new BusinessRuleException(HttpStatus.UNAUTHORIZED, "WRONG_LOGIN", "Wrong user name or password");
            }
            recent.clear();
            return user;
        }
    }
}
