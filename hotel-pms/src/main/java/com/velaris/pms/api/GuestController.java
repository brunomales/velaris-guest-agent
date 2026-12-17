package com.velaris.pms.api;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.velaris.pms.service.IdentityService;
import com.velaris.pms.service.VerificationResult;

@RestController
public class GuestController {

    private final IdentityService identityService;

    public GuestController(IdentityService identityService) {
        this.identityService = identityService;
    }

    /**
     * POST /api/guests/verify
     * Body: {"roomNumber":"204","lastName":"Müller"}  or  {"reservationId":"R008","lastName":"Bianchi"}
     */
    @PostMapping("/api/guests/verify")
    public VerificationResult verify(@RequestBody VerifyRequest request) {
        return identityService.verify(request.roomNumber(), request.reservationId(), request.lastName());
    }

    public record VerifyRequest(String roomNumber, String reservationId, String lastName) {
    }
}
