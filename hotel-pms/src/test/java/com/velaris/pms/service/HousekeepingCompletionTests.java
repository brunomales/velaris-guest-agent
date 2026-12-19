package com.velaris.pms.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.velaris.pms.domain.GuestRequest;
import com.velaris.pms.domain.RequestStatus;

/** Staff mark housekeeping as done on the dashboard. */
@SpringBootTest
class HousekeepingCompletionTests {

    @Autowired GuestRequestService service;

    private static String newKey() {
        return UUID.randomUUID().toString();
    }

    @Test
    void housekeepingCanBeMarkedDoneOnce() {
        GuestRequest q = service.createHousekeeping("R017", List.of("towels"), newKey());

        GuestRequest done = service.complete(q.getId(), "test");
        GuestRequest again = service.complete(q.getId(), "test");

        assertThat(done.getStatus()).isEqualTo(RequestStatus.DONE);
        assertThat(done.getDecidedBy()).isEqualTo("test");
        assertThat(again.getStatus()).isEqualTo(RequestStatus.DONE);
    }

    @Test
    void lateCheckoutCannotBeMarkedDone() {
        GuestRequest q = service.createLateCheckout("R006", LocalTime.of(12, 0), newKey());

        assertThatThrownBy(() -> service.complete(q.getId(), "test"))
                .isInstanceOf(BusinessRuleException.class)
                .hasFieldOrPropertyWithValue("code", "NOT_HOUSEKEEPING");
    }
}
