package com.velaris.pms.service;

import java.util.List;

import org.springframework.stereotype.Service;

import com.velaris.pms.domain.Reservation;
import com.velaris.pms.domain.ReservationStatus;
import com.velaris.pms.repository.ReservationRepository;

/**
 * Checks the precondition for late check-out (policy: room must be free on the departure day).
 * This is a yes/no rule in code: the language model never decides whether a room is free.
 */
@Service
public class LateCheckoutService {

    private final ReservationRepository reservations;

    public LateCheckoutService(ReservationRepository reservations) {
        this.reservations = reservations;
    }

    public LateCheckoutCheck check(Reservation r) {
        String room = r.getRoom().getNumber();

        if (r.getStatus() != ReservationStatus.CHECKED_IN) {
            return new LateCheckoutCheck(r.getId(), room, r.getDepartureDate(), false, "NOT_IN_HOUSE");
        }

        boolean someoneArrives = reservations.existsByRoom_NumberAndArrivalDateAndStatusIn(
                room, r.getDepartureDate(),
                List.of(ReservationStatus.CONFIRMED, ReservationStatus.CHECKED_IN));

        if (someoneArrives) {
            return new LateCheckoutCheck(r.getId(), room, r.getDepartureDate(), false, "ROOM_BOOKED_ON_DEPARTURE_DAY");
        }
        return new LateCheckoutCheck(r.getId(), room, r.getDepartureDate(), true, "OK");
    }
}
