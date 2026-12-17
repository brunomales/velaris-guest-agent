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
import com.velaris.pms.repository.AuditEntryRepository;
import com.velaris.pms.repository.GuestRequestRepository;
import com.velaris.pms.repository.ReservationRepository;

/**
 * Write actions: housekeeping (AUTO), late check-out (APPROVAL), idempotency and audit log.
 * Each test uses a different reservation so tests do not affect each other.
 */
@SpringBootTest
class RequestFlowTests {

    @Autowired GuestRequestService service;
    @Autowired GuestRequestRepository requests;
    @Autowired ReservationRepository reservations;
    @Autowired AuditEntryRepository audit;

    private static String newKey() {
        return UUID.randomUUID().toString();
    }

    @Test
    void housekeepingRequestIsCreatedAsOpen() {
        GuestRequest q = service.createHousekeeping("R004", List.of("Towels", "pillows"), newKey());
        assertThat(q.getStatus()).isEqualTo(RequestStatus.OPEN);
        assertThat(q.getDetails()).isEqualTo("towels, pillows");
    }

    @Test
    void sameIdempotencyKeyNeverCreatesASecondRequest() {
        String key = newKey();
        GuestRequest first = service.createHousekeeping("R011", List.of("baby_cot"), key);
        GuestRequest second = service.createHousekeeping("R011", List.of("baby_cot"), key);

        assertThat(second.getId()).isEqualTo(first.getId());
        assertThat(requests.findAll().stream().filter(q -> key.equals(q.getIdempotencyKey()))).hasSize(1);
    }

    @Test
    void missingIdempotencyKeyIsRejected() {
        assertThatThrownBy(() -> service.createHousekeeping("R004", List.of("towels"), null))
                .isInstanceOf(BusinessRuleException.class)
                .hasFieldOrPropertyWithValue("code", "MISSING_IDEMPOTENCY_KEY");
    }

    @Test
    void unknownHousekeepingItemIsRejected() {
        assertThatThrownBy(() -> service.createHousekeeping("R004", List.of("champagne"), newKey()))
                .hasFieldOrPropertyWithValue("code", "ITEM_NOT_ALLOWED");
    }

    @Test
    void guestWhoIsNotInHouseCannotOrderHousekeeping() {
        assertThatThrownBy(() -> service.createHousekeeping("R012", List.of("towels"), newKey()))
                .hasFieldOrPropertyWithValue("code", "NOT_IN_HOUSE");
    }

    @Test
    void lateCheckoutWaitsForApprovalAndChangesCheckoutTimeOnlyAfterApproval() {
        GuestRequest q = service.createLateCheckout("R001", LocalTime.of(14, 0), newKey());
        assertThat(q.getStatus()).isEqualTo(RequestStatus.PENDING_APPROVAL);
        assertThat(reservations.findById("R001").orElseThrow().getCheckoutTime()).isEqualTo(LocalTime.of(11, 0));

        GuestRequest approved = service.approve(q.getId(), "reception");
        assertThat(approved.getStatus()).isEqualTo(RequestStatus.APPROVED);
        assertThat(reservations.findById("R001").orElseThrow().getCheckoutTime()).isEqualTo(LocalTime.of(14, 0));

        // Approving twice (double click) changes nothing
        assertThat(service.approve(q.getId(), "reception").getStatus()).isEqualTo(RequestStatus.APPROVED);
    }

    @Test
    void lateCheckoutRefusedWhenRoomIsBooked() {
        assertThatThrownBy(() -> service.createLateCheckout("R002", LocalTime.of(14, 0), newKey()))
                .hasFieldOrPropertyWithValue("code", "ROOM_BOOKED_ON_DEPARTURE_DAY");
    }

    @Test
    void lateCheckoutTimeMustBeBetween11And18() {
        assertThatThrownBy(() -> service.createLateCheckout("R005", LocalTime.of(20, 0), newKey()))
                .hasFieldOrPropertyWithValue("code", "INVALID_TIME");
    }

    @Test
    void rejectedRequestDoesNotChangeTheReservation() {
        GuestRequest q = service.createLateCheckout("R005", LocalTime.of(13, 0), newKey());
        GuestRequest rejected = service.reject(q.getId(), "reception", "Room needed early");

        assertThat(rejected.getStatus()).isEqualTo(RequestStatus.REJECTED);
        assertThat(reservations.findById("R005").orElseThrow().getCheckoutTime()).isEqualTo(LocalTime.of(11, 0));
    }

    @Test
    void rejectedAttemptsAreStillWrittenToTheAuditLog() {
        long before = audit.count();
        assertThatThrownBy(() -> service.createHousekeeping("R004", List.of("champagne"), newKey()))
                .isInstanceOf(BusinessRuleException.class);
        assertThat(audit.count()).isEqualTo(before + 1);
    }
}
