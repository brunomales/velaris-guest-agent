package com.velaris.pms.dashboard;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.velaris.pms.dashboard.DashboardViews.EscalationDetail;
import com.velaris.pms.dashboard.DashboardViews.EscalationResult;
import com.velaris.pms.dashboard.DashboardViews.LogItem;
import com.velaris.pms.dashboard.DashboardViews.StaffReply;
import com.velaris.pms.domain.AuditEntry;
import com.velaris.pms.domain.GuestMessage;
import com.velaris.pms.repository.AuditEntryRepository;
import com.velaris.pms.repository.ReservationRepository;
import com.velaris.pms.service.AuditService;
import com.velaris.pms.service.BusinessRuleException;
import com.velaris.pms.service.GuestMessageService;

/**
 * Items the agent passed to staff (complaints, emergencies, requests it may not handle).
 * Staff can reply to the guest and mark an item as handled. Nothing is changed or deleted:
 * every reply and every "handled" is a new line in the audit log that points to the agent's decision.
 */
@Service
public class EscalationService {

    static final String REPLY = "STAFF_REPLY";
    static final String HANDLED = "STAFF_HANDLED";
    private static final int MAX_REPLY_LENGTH = 1000;
    private static final Pattern AUDIT_ID = Pattern.compile("^auditId=(\\d+)");
    private static final Pattern CONVERSATION = Pattern.compile("conversation=([^,]+)");

    private final AuditEntryRepository auditEntries;
    private final ReservationRepository reservations;
    private final AuditService audit;
    private final GuestNotifier notifier;
    private final GuestMessageService guestMessages;
    private final Clock clock;

    public EscalationService(AuditEntryRepository auditEntries, ReservationRepository reservations,
                             AuditService audit, GuestNotifier notifier, GuestMessageService guestMessages,
                             Clock clock) {
        this.auditEntries = auditEntries;
        this.reservations = reservations;
        this.audit = audit;
        this.notifier = notifier;
        this.guestMessages = guestMessages;
        this.clock = clock;
    }

    /** Open items from today and yesterday, newest first. */
    @Transactional(readOnly = true)
    public List<LogItem> open() {
        Instant from = LocalDate.now(clock).minusDays(1).atStartOfDay(clock.getZone()).toInstant();
        Set<Long> handled = new HashSet<>();
        for (AuditEntry e : auditEntries.findByActionAndTimestampGreaterThanEqual(HANDLED, from)) {
            Long id = referencedId(e);
            if (id != null) {
                handled.add(id);
            }
        }
        return auditEntries.findByActionAndTimestampGreaterThanEqual("AGENT_DECISION", from).stream()
                .map(DashboardService::toLogItem)
                .filter(DashboardService::passedToStaff)
                .filter(item -> !handled.contains(item.id()))
                .sorted(Comparator.comparing(LogItem::id).reversed())
                .toList();
    }

    @Transactional(readOnly = true)
    public EscalationDetail detail(Long auditId) {
        AuditEntry decision = findDecision(auditId);
        LogItem item = DashboardService.toLogItem(decision);
        var reservation = decision.getReservationId() == null ? null
                : reservations.findById(decision.getReservationId()).orElse(null);

        boolean handled = false;
        List<StaffReply> replies = new java.util.ArrayList<>();
        for (AuditEntry e : auditEntries.findByActionInAndTimestampGreaterThanEqualOrderByIdAsc(
                List.of(REPLY, HANDLED), decision.getTimestamp())) {
            if (!auditId.equals(referencedId(e))) {
                continue;
            }
            if (HANDLED.equals(e.getAction())) {
                handled = true;
            } else {
                replies.add(new StaffReply(e.getTimestamp(), e.getActor(), replyText(e), "SENT".equals(e.getOutcome())));
            }
        }
        return new EscalationDetail(item,
                reservation == null ? null : reservation.getGuest().getFirstName() + " " + reservation.getGuest().getLastName(),
                reservation == null ? null : reservation.getRoom().getNumber(),
                reservation != null && reservation.getGuest().isVip(),
                handled, replies,
                guestMessages.find(auditId).map(GuestMessage::getText).orElse(null),
                guestMessages.find(auditId).map(GuestMessage::getExpiresAt).orElse(null));
    }

    /** Sends the staff reply to the guest through n8n; optionally marks the item as handled. */
    public EscalationResult reply(Long auditId, String staff, String text, boolean markHandled) {
        AuditEntry decision = findDecision(auditId);
        if (text == null || text.isBlank()) {
            throw BusinessRuleException.badRequest("EMPTY_REPLY", "The reply is empty");
        }
        String clean = text.strip();
        if (clean.length() > MAX_REPLY_LENGTH) {
            throw BusinessRuleException.badRequest("REPLY_TOO_LONG", "At most " + MAX_REPLY_LENGTH + " characters");
        }
        boolean sent = notifier.send(conversationOf(decision), "Reception: " + clean);
        // The hotel's own reply is kept (who said what to the guest); the guest's message never is.
        audit.record("staff:" + staff, REPLY, decision.getReservationId(), null, sent ? "SENT" : "NOT_SENT",
                "auditId=" + auditId + " | " + clean);
        boolean handled = markHandled && markHandled(auditId, staff);
        return new EscalationResult(handled || isHandled(auditId, decision), sent);
    }

    /** Idempotent: marking twice adds nothing. */
    public EscalationResult handle(Long auditId, String staff) {
        AuditEntry decision = findDecision(auditId);
        markHandled(auditId, staff);
        return new EscalationResult(isHandled(auditId, decision), false);
    }

    // ---------- Helpers ----------

    private boolean markHandled(Long auditId, String staff) {
        AuditEntry decision = findDecision(auditId);
        if (!isHandled(auditId, decision)) {
            audit.record("staff:" + staff, HANDLED, decision.getReservationId(), null, "HANDLED", "auditId=" + auditId);
        }
        return true;
    }

    private boolean isHandled(Long auditId, AuditEntry decision) {
        return auditEntries.findByActionInAndTimestampGreaterThanEqualOrderByIdAsc(List.of(HANDLED), decision.getTimestamp())
                .stream().anyMatch(e -> auditId.equals(referencedId(e)));
    }

    private AuditEntry findDecision(Long auditId) {
        return auditEntries.findById(auditId)
                .filter(e -> "AGENT_DECISION".equals(e.getAction()))
                .orElseThrow(() -> BusinessRuleException.notFound("ESCALATION_NOT_FOUND", "No such agent decision"));
    }

    private static Long referencedId(AuditEntry e) {
        if (e.getDetails() == null) {
            return null;
        }
        Matcher m = AUDIT_ID.matcher(e.getDetails());
        return m.find() ? Long.valueOf(m.group(1)) : null;
    }

    private static String replyText(AuditEntry e) {
        String d = e.getDetails();
        int bar = d == null ? -1 : d.indexOf(" | ");
        return bar < 0 ? "" : d.substring(bar + 3);
    }

    private static String conversationOf(AuditEntry decision) {
        Matcher m = CONVERSATION.matcher(decision.getDetails() == null ? "" : decision.getDetails());
        return m.find() ? m.group(1).trim() : null;
    }
}
