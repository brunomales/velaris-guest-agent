package com.velaris.pms.dashboard;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalTime;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.velaris.pms.dashboard.DashboardViews.Check;
import com.velaris.pms.dashboard.DashboardViews.GuestItem;
import com.velaris.pms.dashboard.DashboardViews.LogItem;
import com.velaris.pms.dashboard.DashboardViews.Overview;
import com.velaris.pms.dashboard.DashboardViews.RequestDetail;
import com.velaris.pms.dashboard.DashboardViews.RequestItem;
import com.velaris.pms.domain.GuestRequest;
import com.velaris.pms.service.AuditService;
import com.velaris.pms.service.GuestRequestService;

/** Staff dashboard. Uses reservations no other test touches (R015, R017, R021). */
@SpringBootTest
class DashboardServiceTests {

    @Autowired DashboardService dashboard;
    @Autowired GuestRequestService requests;
    @Autowired AuditService audit;

    private static String newKey() {
        return UUID.randomUUID().toString();
    }

    @Test
    void lateCheckoutDetailShowsWhatTheAgentChecked() {
        GuestRequest q = requests.createLateCheckout("R021", LocalTime.of(13, 0), newKey(), "tg-1001");

        RequestDetail d = dashboard.detail(q.getId());

        assertThat(d.checks()).hasSize(4).allMatch(Check::ok);
        assertThat(d.price()).isEqualTo("EUR 50");
        assertThat(d.rule()).contains("APPROVAL");
        assertThat(d.history()).isNotEmpty();
    }

    @Test
    void overviewListsWaitingRequestsAndGuestsInHouse() {
        GuestRequest q = requests.createLateCheckout("R017", LocalTime.of(16, 0), newKey(), "tg-1002");

        Overview o = dashboard.overview();

        assertThat(o.pending()).extracting(RequestItem::id).contains(q.getId());
        assertThat(o.inHouse()).isEqualTo(9);
        assertThat(o.guests()).extracting(GuestItem::room).contains("109", "204");
    }

    @Test
    void agentDecisionIsReadableAndConversationIdIsShortened() {
        audit.record(AuditService.AGENT, "AGENT_DECISION", "R004", null, "ESCALATE",
                "conversation=tg-123456789, intent=complaint, policyAction=complaint, category=ESCALATE, manipulation=false, staffAlert=true, urgent=true");

        LogItem newest = dashboard.overview().log().get(0);

        assertThat(newest.intent()).isEqualTo("complaint");
        assertThat(newest.category()).isEqualTo("ESCALATE");
        assertThat(newest.conversation()).endsWith("6789").doesNotContain("12345");
        assertThat(DashboardService.passedToStaff(newest)).isTrue();
        assertThat(newest.urgent()).isTrue();
    }

    @Test
    void guestMessageAfterApprovalNamesTimeFeeAndNote() {
        GuestRequest q = requests.createLateCheckout("R015", LocalTime.of(14, 0), newKey(), "tg-1003");
        GuestRequest approved = requests.approve(q.getId(), "test");

        String text = GuestNotifier.decisionText(approved, "Enjoy your last morning.");

        assertThat(text).contains("14:00").contains("EUR 50").contains("Note from reception: Enjoy your last morning.");
    }
}
