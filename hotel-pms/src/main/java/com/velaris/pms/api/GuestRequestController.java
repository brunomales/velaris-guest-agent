package com.velaris.pms.api;

import java.time.LocalTime;
import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.velaris.pms.domain.RequestStatus;
import com.velaris.pms.domain.RequestType;
import com.velaris.pms.service.GuestRequestService;

@RestController
public class GuestRequestController {

    private static final String IDEMPOTENCY_HEADER = "Idempotency-Key";

    private final GuestRequestService service;

    public GuestRequestController(GuestRequestService service) {
        this.service = service;
    }

    /** POST /api/requests/housekeeping  Header: Idempotency-Key  Body: {"reservationId":"R004","items":["towels"]} */
    @PostMapping("/api/requests/housekeeping")
    public GuestRequestView housekeeping(@RequestHeader(value = IDEMPOTENCY_HEADER, required = false) String key,
                                         @RequestBody HousekeepingBody body) {
        return GuestRequestView.from(service.createHousekeeping(body.reservationId(), body.items(), key, body.conversationId()));
    }

    /** POST /api/requests/late-checkout  Header: Idempotency-Key  Body: {"reservationId":"R001","requestedTime":"14:00"} */
    @PostMapping("/api/requests/late-checkout")
    public GuestRequestView lateCheckout(@RequestHeader(value = IDEMPOTENCY_HEADER, required = false) String key,
                                         @RequestBody LateCheckoutBody body) {
        return GuestRequestView.from(service.createLateCheckout(body.reservationId(), body.requestedTime(), key, body.conversationId()));
    }

    /**
     * POST /api/requests/approval  Header: Idempotency-Key
     * Body: {"reservationId":"R007","type":"PET","details":"Please register my dog","conversationId":"tg-1"}
     */
    @PostMapping("/api/requests/approval")
    public GuestRequestView approval(@RequestHeader(value = IDEMPOTENCY_HEADER, required = false) String key,
                                     @RequestBody ApprovalBody body) {
        return GuestRequestView.from(service.createApprovalRequest(body.type(), body.reservationId(), body.details(),
                body.requestedTime(), key, body.conversationId()));
    }

    /** POST /api/requests/5/approve  Body: {"staff":"reception"} */
    @PostMapping("/api/requests/{id}/approve")
    public GuestRequestView approve(@PathVariable Long id, @RequestBody DecisionBody body) {
        return GuestRequestView.from(service.approve(id, body.staff()));
    }

    /** POST /api/requests/5/reject  Body: {"staff":"reception","note":"Room needed for an early arrival"} */
    @PostMapping("/api/requests/{id}/reject")
    public GuestRequestView reject(@PathVariable Long id, @RequestBody DecisionBody body) {
        return GuestRequestView.from(service.reject(id, body.staff(), body.note()));
    }

    /** GET /api/requests  or  /api/requests?status=PENDING_APPROVAL */
    @GetMapping("/api/requests")
    public List<GuestRequestView> list(@RequestParam(required = false) RequestStatus status) {
        return service.list(status).stream().map(GuestRequestView::from).toList();
    }

    @GetMapping("/api/requests/{id}")
    public GuestRequestView get(@PathVariable Long id) {
        return GuestRequestView.from(service.get(id));
    }

    public record HousekeepingBody(String reservationId, List<String> items, String conversationId) {
    }

    public record LateCheckoutBody(String reservationId, LocalTime requestedTime, String conversationId) {
    }

    public record DecisionBody(String staff, String note) {
    }

    public record ApprovalBody(String reservationId, RequestType type, String details, LocalTime requestedTime,
                               String conversationId) {
    }
}
