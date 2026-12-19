package com.velaris.pms.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalTime;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.velaris.pms.dashboard.DashboardService;
import com.velaris.pms.dashboard.DashboardViews.Check;
import com.velaris.pms.dashboard.DashboardViews.RequestDetail;
import com.velaris.pms.dashboard.GuestNotifier;
import com.velaris.pms.domain.GuestRequest;
import com.velaris.pms.domain.RequestStatus;
import com.velaris.pms.domain.RequestType;

/** Dog registration, early check-in, transfer and table/spa bookings wait for staff. R007, R009, R010, R013 only here. */
@SpringBootTest
class ApprovalRequestTests {

    @Autowired GuestRequestService service;
    @Autowired DashboardService dashboard;

    private static String newKey() {
        return UUID.randomUUID().toString();
    }

    @Test
    void dogRegistrationWaitsForStaffAndKeepsMaskedDetails() {
        GuestRequest q = service.createApprovalRequest(RequestType.PET, "R007",
                "Please register my dog, pay with 4111 1111 1111 1234", null, newKey(), "tg-2001");

        assertThat(q.getStatus()).isEqualTo(RequestStatus.PENDING_APPROVAL);
        assertThat(q.getDetails()).contains("•••• •••• •••• 1234").doesNotContain("4111 1111");

        RequestDetail d = dashboard.detail(q.getId());
        assertThat(d.checks()).anyMatch(Check::info);
        assertThat(d.rule()).startsWith("register_pet");
    }

    @Test
    void sameKindOfRequestCannotWaitTwice() {
        service.createApprovalRequest(RequestType.AIRPORT_TRANSFER, "R010", "Transfer on arrival", null, newKey(), "tg-2002");

        assertThatThrownBy(() -> service.createApprovalRequest(RequestType.AIRPORT_TRANSFER, "R010",
                "Transfer again", null, newKey(), "tg-2002"))
                .isInstanceOf(BusinessRuleException.class)
                .hasFieldOrPropertyWithValue("code", "ALREADY_PENDING");
    }

    @Test
    void cancelledBookingGetsNoRequest() {
        assertThatThrownBy(() -> service.createApprovalRequest(RequestType.TABLE_OR_SPA_BOOKING, "R013",
                "Table for two", null, newKey(), "tg-2003"))
                .isInstanceOf(BusinessRuleException.class)
                .hasFieldOrPropertyWithValue("code", "NOT_ACTIVE");
    }

    @Test
    void earlyCheckinMustBeBeforeThreeAndApprovalTellsTheGuest() {
        assertThatThrownBy(() -> service.createApprovalRequest(RequestType.EARLY_CHECKIN, "R009",
                "Can I check in at 16:00?", LocalTime.of(16, 0), newKey(), "tg-2004"))
                .isInstanceOf(BusinessRuleException.class)
                .hasFieldOrPropertyWithValue("code", "INVALID_TIME");

        GuestRequest q = service.createApprovalRequest(RequestType.EARLY_CHECKIN, "R009",
                "Can I check in at 12:00?", LocalTime.of(12, 0), newKey(), "tg-2004");
        GuestRequest approved = service.approve(q.getId(), "test");

        assertThat(GuestNotifier.decisionText(approved, null)).contains("early check-in").contains("confirmed");
    }
}
