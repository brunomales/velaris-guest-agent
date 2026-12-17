package com.velaris.pms.service;

import java.util.Locale;
import java.util.Optional;

import org.springframework.stereotype.Service;

import com.velaris.pms.domain.Reservation;
import com.velaris.pms.domain.ReservationStatus;
import com.velaris.pms.repository.ReservationRepository;

/**
 * Identity verification (see docs/policy.md):
 * - in-house guest: room number + last name
 * - future booking: reservation ID + last name
 * Counting failed attempts is done by the agent (n8n), which knows the conversation.
 */
@Service
public class IdentityService {

    private final ReservationRepository reservations;

    public IdentityService(ReservationRepository reservations) {
        this.reservations = reservations;
    }

    public VerificationResult verify(String roomNumber, String reservationId, String lastName) {
        if (isBlank(lastName)) {
            return VerificationResult.failed();
        }

        Optional<Reservation> candidate;
        if (!isBlank(reservationId)) {
            candidate = reservations.findById(reservationId.trim().toUpperCase(Locale.ROOT))
                    .filter(r -> r.getStatus() == ReservationStatus.CONFIRMED
                            || r.getStatus() == ReservationStatus.CHECKED_IN);
        } else if (!isBlank(roomNumber)) {
            candidate = reservations.findFirstByRoom_NumberAndStatus(roomNumber.trim(), ReservationStatus.CHECKED_IN);
        } else {
            return VerificationResult.failed();
        }

        return candidate
                .filter(r -> NameMatcher.sameName(r.getGuest().getLastName(), lastName))
                .map(VerificationResult::success)
                .orElseGet(VerificationResult::failed);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
