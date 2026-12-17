package com.velaris.pms.api;

import java.time.LocalDate;
import java.time.LocalTime;

import com.velaris.pms.domain.Reservation;

/**
 * What the assistant may see about a reservation.
 * Internal notes, email and other staff-only fields are deliberately left out.
 */
public record ReservationView(
        String id,
        String guestFirstName,
        String guestLastName,
        boolean vip,
        String roomNumber,
        String roomType,
        LocalDate arrivalDate,
        LocalDate departureDate,
        LocalTime checkoutTime,
        String status,
        int adults,
        int children,
        String ratePlan,
        String channel,
        boolean breakfastIncluded) {

    static ReservationView from(Reservation r) {
        return new ReservationView(
                r.getId(),
                r.getGuest().getFirstName(),
                r.getGuest().getLastName(),
                r.getGuest().isVip(),
                r.getRoom().getNumber(),
                r.getRoom().getTypeName(),
                r.getArrivalDate(),
                r.getDepartureDate(),
                r.getCheckoutTime(),
                r.getStatus().name(),
                r.getAdults(),
                r.getChildren(),
                r.getRatePlan(),
                r.getChannel(),
                r.isBreakfastIncluded());
    }
}
