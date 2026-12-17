package com.velaris.pms.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.velaris.pms.repository.ReservationRepository;

/**
 * Tests the scenarios built into the seed data (see src/main/resources/seed/README.md).
 */
@SpringBootTest
class ScenarioTests {

    @Autowired IdentityService identity;
    @Autowired LateCheckoutService lateCheckout;
    @Autowired AvailabilityService availability;
    @Autowired ReservationRepository reservations;
    @Autowired Clock clock;

    // --- Identity verification ---

    @Test
    void inHouseGuestVerifiesWithRoomAndLastName() {
        VerificationResult result = identity.verify("204", null, "Müller");
        assertThat(result.verified()).isTrue();
        assertThat(result.reservationId()).isEqualTo("R001");
    }

    @Test
    void lastNameIgnoresAccentsAndCase() {
        assertThat(identity.verify("204", null, "muller").verified()).isTrue();
        assertThat(identity.verify("204", null, "MÜLLER").verified()).isTrue();
    }

    @Test
    void wrongLastNameFails() {
        assertThat(identity.verify("204", null, "Carter").verified()).isFalse();
    }

    @Test
    void guestsWithTheSameLastNameAreToldApartByRoom() {
        assertThat(identity.verify("212", null, "Smith").reservationId()).isEqualTo("R004");
        assertThat(identity.verify("306", null, "Smith").reservationId()).isEqualTo("R005");
    }

    @Test
    void futureBookingVerifiesWithReservationId() {
        assertThat(identity.verify(null, "R008", "Bianchi").verified()).isTrue();
        assertThat(identity.verify(null, "r008", "bianchi").verified()).isTrue();
    }

    @Test
    void cancelledAndCheckedOutBookingsCannotVerify() {
        assertThat(identity.verify(null, "R013", "Murphy").verified()).isFalse();   // cancelled
        assertThat(identity.verify(null, "R012", "Tanaka").verified()).isFalse();   // checked out
    }

    @Test
    void missingDataFails() {
        assertThat(identity.verify(null, null, "Müller").verified()).isFalse();
        assertThat(identity.verify("204", null, "").verified()).isFalse();
    }

    // --- Late check-out precondition ---

    @Test
    void lateCheckoutPossibleWhenRoomIsFree() {
        LateCheckoutCheck check = lateCheckout.check(reservations.findById("R001").orElseThrow());
        assertThat(check.eligible()).isTrue();
        assertThat(check.reason()).isEqualTo("OK");
    }

    @Test
    void lateCheckoutNotPossibleWhenSomeoneArrives() {
        LateCheckoutCheck check = lateCheckout.check(reservations.findById("R002").orElseThrow());
        assertThat(check.eligible()).isFalse();
        assertThat(check.reason()).isEqualTo("ROOM_BOOKED_ON_DEPARTURE_DAY");
    }

    @Test
    void lateCheckoutNotPossibleForGuestNotInHouse() {
        LateCheckoutCheck check = lateCheckout.check(reservations.findById("R012").orElseThrow());
        assertThat(check.eligible()).isFalse();
        assertThat(check.reason()).isEqualTo("NOT_IN_HOUSE");
    }

    // --- Availability ---

    @Test
    void noRoomForFiveGuests() {
        LocalDate from = LocalDate.now(clock).plusDays(1);
        assertThat(availability.findAvailable(from, from.plusDays(2), 5)).isEmpty();
    }

    @Test
    void someRoomsFreeForTwoGuests() {
        LocalDate from = LocalDate.now(clock).plusDays(1);
        assertThat(availability.findAvailable(from, from.plusDays(2), 2)).isNotEmpty();
    }
}
