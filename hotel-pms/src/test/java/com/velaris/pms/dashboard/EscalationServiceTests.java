package com.velaris.pms.dashboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;

import com.velaris.pms.dashboard.DashboardViews.EscalationDetail;
import com.velaris.pms.dashboard.DashboardViews.EscalationResult;
import com.velaris.pms.dashboard.DashboardViews.LogItem;
import com.velaris.pms.repository.AuditEntryRepository;
import com.velaris.pms.service.AuditService;
import com.velaris.pms.service.BusinessRuleException;

/** Replies and "handled" on items the agent passed to staff. No n8n in tests, so guests are never notified. */
@SpringBootTest
class EscalationServiceTests {

    @Autowired EscalationService escalations;
    @Autowired AuditService audit;
    @Autowired AuditEntryRepository auditEntries;

    private Long newEscalation(String intent) {
        audit.record(AuditService.AGENT, "AGENT_DECISION", "R004", null, "ESCALATE",
                "conversation=tg-555000111, intent=" + intent + ", policyAction=" + intent
                        + ", category=ESCALATE, manipulation=false, staffAlert=true, urgent=false");
        return auditEntries.findAllByOrderByIdDesc(PageRequest.of(0, 1)).get(0).getId();
    }

    @Test
    void replyAndMarkHandledClosesTheItemAndKeepsTheReply() {
        Long id = newEscalation("human_requested");
        assertThat(escalations.open()).extracting(LogItem::id).contains(id);

        EscalationResult result = escalations.reply(id, "test", "A colleague is on the way to your room.", true);

        assertThat(result.handled()).isTrue();
        assertThat(result.guestNotified()).isFalse();
        assertThat(escalations.open()).extracting(LogItem::id).doesNotContain(id);
        EscalationDetail detail = escalations.detail(id);
        assertThat(detail.handled()).isTrue();
        assertThat(detail.replies()).singleElement()
                .satisfies(r -> assertThat(r.text()).isEqualTo("A colleague is on the way to your room."));
    }

    @Test
    void replyWithoutMarkingKeepsTheItemOpen() {
        Long id = newEscalation("complaint");

        escalations.reply(id, "test", "Which room are you in?", false);

        assertThat(escalations.open()).extracting(LogItem::id).contains(id);
    }

    @Test
    void markingHandledTwiceAddsOneLine() {
        Long id = newEscalation("booking_change");

        escalations.handle(id, "test");
        escalations.handle(id, "test");

        long lines = auditEntries.findAll().stream()
                .filter(e -> EscalationService.HANDLED.equals(e.getAction()))
                .filter(e -> ("auditId=" + id).equals(e.getDetails()))
                .count();
        assertThat(lines).isEqualTo(1);
    }

    @Test
    void emptyReplyIsRejected() {
        Long id = newEscalation("complaint");

        assertThatThrownBy(() -> escalations.reply(id, "test", "  ", true))
                .isInstanceOf(BusinessRuleException.class)
                .hasFieldOrPropertyWithValue("code", "EMPTY_REPLY");
    }
}
