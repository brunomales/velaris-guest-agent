package com.velaris.pms.api;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.velaris.pms.service.SessionService;
import com.velaris.pms.service.SessionView;

/** Conversation memory for the agent. */
@RestController
public class SessionController {

    private final SessionService sessions;

    public SessionController(SessionService sessions) {
        this.sessions = sessions;
    }

    /** GET /api/sessions/tg-123 */
    @GetMapping("/api/sessions/{conversationId}")
    public SessionView get(@PathVariable String conversationId) {
        return sessions.get(conversationId);
    }

    /**
     * POST /api/sessions/tg-123/identify  Body: {"roomNumber":"204","reservationId":null,"lastName":"Müller"}
     * Called for every message; checks identity only when details are present.
     */
    @PostMapping("/api/sessions/{conversationId}/identify")
    public SessionView identify(@PathVariable String conversationId, @RequestBody IdentifyBody body) {
        return sessions.identify(conversationId, body.roomNumber(), body.reservationId(), body.lastName());
    }

    /** DELETE /api/sessions/tg-123  ("/reset" in Telegram) */
    @DeleteMapping("/api/sessions/{conversationId}")
    public SessionView reset(@PathVariable String conversationId) {
        sessions.reset(conversationId);
        return sessions.get(conversationId);
    }

    public record IdentifyBody(String roomNumber, String reservationId, String lastName) {
    }
}
