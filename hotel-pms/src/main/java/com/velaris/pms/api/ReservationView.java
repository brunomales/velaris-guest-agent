package com.velaris.pms.api;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Locale;

import com.velaris.pms.domain.Reservation;

/**
 * What the assistant may see about a reservation.
 * Internal notes, email and other staff-only fields are deliberately left out.
 *
 * Dates are also given as ready-made text ("Saturday, 19 December 2026", "tomorrow"):
 * small language models get weekdays and date arithmetic wrong, so the code does it.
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
        String arrivalText,
        String departureText,
        String arrivalRelative,
        String departureRelative,
        long nights,
        LocalTime checkoutTime,
        String status,
        int adults,
        int children,
        String ratePlan,
        String channel,
        boolean breakfastIncluded) {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.ENGLISH);

    static ReservationView from(Reservation r, LocalDate today) {
        return new ReservationView(
                r.getId(),
                r.getGuest().getFirstName(),
                r.getGuest().getLastName(),
                r.getGuest().isVip(),
                r.getRoom().getNumber(),
                r.getRoom().getTypeName(),
                r.getArrivalDate(),
                r.getDepartureDate(),
                DAY.format(r.getArrivalDate()),
                DAY.format(r.getDepartureDate()),
                relative(today, r.getArrivalDate()),
                relative(today, r.getDepartureDate()),
                ChronoUnit.DAYS.between(r.getArrivalDate(), r.getDepartureDate()),
                r.getCheckoutTime(),
                r.getStatus().name(),
                r.getAdults(),
                r.getChildren(),
                r.getRatePlan(),
                r.getChannel(),
                r.isBreakfastIncluded());
    }

    /** "today", "tomorrow", "yesterday", "in 3 days", "3 days ago". */
    static String relative(LocalDate today, LocalDate date) {
        long d = ChronoUnit.DAYS.between(today, date);
        if (d == 0) return "today";
        if (d == 1) return "tomorrow";
        if (d == -1) return "yesterday";
        return d > 0 ? "in " + d + " days" : (-d) + " days ago";
    }
}
