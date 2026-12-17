package com.velaris.pms.api;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.velaris.pms.service.AvailabilityService;
import com.velaris.pms.service.RoomTypeAvailability;

@RestController
public class AvailabilityController {

    private static final int MAX_NIGHTS = 30;
    private static final int MAX_GUESTS_PER_ROOM = 4;

    private final AvailabilityService availabilityService;
    private final Clock clock;

    public AvailabilityController(AvailabilityService availabilityService, Clock clock) {
        this.availabilityService = availabilityService;
        this.clock = clock;
    }

    /** GET /api/availability?from=2026-12-20&to=2026-12-23&guests=2 */
    @GetMapping("/api/availability")
    public AvailabilityResponse availability(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "2") int guests) {

        if (!from.isBefore(to)) {
            throw badRequest("'to' must be after 'from'");
        }
        if (from.isBefore(LocalDate.now(clock))) {
            throw badRequest("'from' cannot be in the past");
        }
        if (ChronoUnit.DAYS.between(from, to) > MAX_NIGHTS) {
            throw badRequest("Maximum " + MAX_NIGHTS + " nights");
        }
        if (guests < 1 || guests > MAX_GUESTS_PER_ROOM) {
            throw badRequest("guests must be between 1 and " + MAX_GUESTS_PER_ROOM);
        }

        List<RoomTypeAvailability> available = availabilityService.findAvailable(from, to, guests);
        return new AvailabilityResponse(from, to, guests, available);
    }

    public record AvailabilityResponse(LocalDate from, LocalDate to, int guests,
                                       List<RoomTypeAvailability> available) {
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
