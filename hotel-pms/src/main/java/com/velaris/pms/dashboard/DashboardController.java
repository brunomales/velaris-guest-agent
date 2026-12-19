package com.velaris.pms.dashboard;

import java.net.URI;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.velaris.pms.dashboard.DashboardViews.DecisionResult;
import com.velaris.pms.dashboard.DashboardViews.EscalationDetail;
import com.velaris.pms.dashboard.DashboardViews.EscalationResult;
import com.velaris.pms.dashboard.DashboardViews.Overview;
import com.velaris.pms.dashboard.DashboardViews.RequestDetail;
import com.velaris.pms.domain.GuestRequest;
import com.velaris.pms.service.GuestRequestService;

/**
 * Staff dashboard: http://localhost:8080/dashboard (login: DASHBOARD_USER / DASHBOARD_PASSWORD).
 * The page itself is static (resources/static/dashboard); it reads /dashboard/api/** every few seconds.
 */
@RestController
public class DashboardController {

    private static final String STAFF = "dashboard";

    private final DashboardService dashboard;
    private final GuestRequestService requests;
    private final GuestNotifier notifier;
    private final EscalationService escalations;

    public DashboardController(DashboardService dashboard, GuestRequestService requests, GuestNotifier notifier,
                               EscalationService escalations) {
        this.dashboard = dashboard;
        this.requests = requests;
        this.notifier = notifier;
        this.escalations = escalations;
    }

    @GetMapping({"/dashboard", "/dashboard/"})
    public ResponseEntity<Void> page() {
        return ResponseEntity.status(302).location(URI.create("/dashboard/index.html")).build();
    }

    @GetMapping("/dashboard/api/overview")
    public Overview overview() {
        return dashboard.overview();
    }

    @GetMapping("/dashboard/api/requests/{id}")
    public RequestDetail detail(@PathVariable Long id) {
        return dashboard.detail(id);
    }

    /** Same rules as the Telegram buttons (GuestRequestService), then the guest is told through n8n. */
    @PostMapping("/dashboard/api/requests/{id}/approve")
    public DecisionResult approve(@PathVariable Long id, @RequestBody(required = false) NoteBody body) {
        GuestRequest q = requests.approve(id, STAFF);
        return new DecisionResult(q.getStatus().name(), notifier.send(q.getConversationId(),
                GuestNotifier.decisionText(q, body == null ? null : body.note())));
    }

    @PostMapping("/dashboard/api/requests/{id}/reject")
    public DecisionResult reject(@PathVariable Long id, @RequestBody(required = false) NoteBody body) {
        String note = body == null ? null : body.note();
        GuestRequest q = requests.reject(id, STAFF, note);
        return new DecisionResult(q.getStatus().name(), notifier.send(q.getConversationId(),
                GuestNotifier.decisionText(q, note)));
    }

    /** Housekeeping carried out. The guest is not messaged again: the agent already confirmed the request. */
    @PostMapping("/dashboard/api/requests/{id}/done")
    public DecisionResult done(@PathVariable Long id) {
        return new DecisionResult(requests.complete(id, STAFF).getStatus().name(), false);
    }

    // ---------- Items the agent passed to staff ----------

    @GetMapping("/dashboard/api/escalations/{auditId}")
    public EscalationDetail escalation(@PathVariable Long auditId) {
        return escalations.detail(auditId);
    }

    @PostMapping("/dashboard/api/escalations/{auditId}/reply")
    public EscalationResult reply(@PathVariable Long auditId, @RequestBody ReplyBody body) {
        return escalations.reply(auditId, STAFF, body.text(), body.markHandled());
    }

    @PostMapping("/dashboard/api/escalations/{auditId}/handled")
    public EscalationResult handled(@PathVariable Long auditId) {
        return escalations.handle(auditId, STAFF);
    }

    public record NoteBody(String note) {
    }

    public record ReplyBody(String text, boolean markHandled) {
    }
}
