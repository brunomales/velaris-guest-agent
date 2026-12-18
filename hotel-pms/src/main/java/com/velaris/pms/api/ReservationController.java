package com.velaris.pms.api;

import java.time.Clock;
import java.time.LocalDate;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.velaris.pms.domain.Reservation;
import com.velaris.pms.repository.ReservationRepository;
import com.velaris.pms.service.LateCheckoutCheck;
import com.velaris.pms.service.LateCheckoutService;

/**
 * Reservation endpoints. The agent calls these only after /api/guests/verify succeeded.
 * (Service-to-service authentication between n8n and this API is added in a later step.)
 */
@RestController
public class ReservationController {

    private final ReservationRepository reservations;
    private final LateCheckoutService lateCheckoutService;
    private final Clock clock;

    public ReservationController(ReservationRepository reservations, LateCheckoutService lateCheckoutService,
                                 Clock clock) {
        this.reservations = reservations;
        this.lateCheckoutService = lateCheckoutService;
        this.clock = clock;
    }

    /** GET /api/reservations/R001 */
    @GetMapping("/api/reservations/{id}")
    public ReservationView get(@PathVariable String id) {
        return ReservationView.from(find(id), LocalDate.now(clock));
    }

    /** GET /api/reservations/R001/late-checkout-check */
    @GetMapping("/api/reservations/{id}/late-checkout-check")
    public LateCheckoutCheck lateCheckoutCheck(@PathVariable String id) {
        return lateCheckoutService.check(find(id));
    }

    private Reservation find(String id) {
        return reservations.findById(id.toUpperCase())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Reservation not found"));
    }
}
