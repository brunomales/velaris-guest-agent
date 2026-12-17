package com.velaris.pms.service;

import java.time.LocalDate;

/**
 * Can this reservation get a late check-out?
 * reason: OK, NOT_IN_HOUSE or ROOM_BOOKED_ON_DEPARTURE_DAY
 */
public record LateCheckoutCheck(
        String reservationId,
        String roomNumber,
        LocalDate departureDate,
        boolean eligible,
        String reason) {
}
