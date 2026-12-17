package com.velaris.pms.api;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.velaris.pms.domain.ReservationStatus;
import com.velaris.pms.repository.GuestRepository;
import com.velaris.pms.repository.ReservationRepository;
import com.velaris.pms.repository.RoomRepository;

/**
 * Simple overview to check that the seed data was loaded.
 * GET http://localhost:8080/api/summary
 */
@RestController
public class SummaryController {

    private final Clock clock;
    private final RoomRepository rooms;
    private final GuestRepository guests;
    private final ReservationRepository reservations;

    public SummaryController(Clock clock, RoomRepository rooms, GuestRepository guests,
                             ReservationRepository reservations) {
        this.clock = clock;
        this.rooms = rooms;
        this.guests = guests;
        this.reservations = reservations;
    }

    @GetMapping("/api/summary")
    public Map<String, Object> summary() {
        return Map.of(
                "today", LocalDate.now(clock).toString(),
                "rooms", rooms.count(),
                "guests", guests.count(),
                "reservations", reservations.count(),
                "inHouse", reservations.countByStatus(ReservationStatus.CHECKED_IN));
    }
}
