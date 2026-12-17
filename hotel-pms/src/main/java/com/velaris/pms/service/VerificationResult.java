package com.velaris.pms.service;

import com.velaris.pms.domain.Reservation;

/**
 * Result of an identity check. On failure no reason is given on purpose:
 * telling the caller "the room exists but the name is wrong" would leak information.
 */
public record VerificationResult(
        boolean verified,
        String reservationId,
        String guestFirstName,
        String roomNumber,
        String status,
        boolean vip) {

    static VerificationResult success(Reservation r) {
        return new VerificationResult(true, r.getId(), r.getGuest().getFirstName(),
                r.getRoom().getNumber(), r.getStatus().name(), r.getGuest().isVip());
    }

    static VerificationResult failed() {
        return new VerificationResult(false, null, null, null, null, false);
    }
}
