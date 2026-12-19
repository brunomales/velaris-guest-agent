package com.velaris.pms.mcp;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

import com.velaris.pms.api.KnowledgeController;
import com.velaris.pms.domain.GuestRequest;
import com.velaris.pms.domain.RequestType;
import com.velaris.pms.domain.Reservation;
import com.velaris.pms.repository.GuestRequestRepository;
import com.velaris.pms.repository.ReservationRepository;
import com.velaris.pms.service.AvailabilityService;
import com.velaris.pms.service.BusinessRuleException;
import com.velaris.pms.service.GuestRequestService;
import com.velaris.pms.service.IdentityService;
import com.velaris.pms.service.NameMatcher;
import com.velaris.pms.service.RoomTypeAvailability;
import com.velaris.pms.service.VerificationResult;

/**
 * Hotel actions as MCP tools, for any AI agent that speaks MCP (Streamable HTTP at /mcp, Bearer key).
 *
 * The tools only call the same services as the REST API, so the same rules apply to every agent:
 * identity check on every call (room or reservation number + last name), approval by staff for risky actions,
 * idempotency keys, audit log. Each tool is marked read-only or write with the standard MCP hints.
 * Refusals (identity, hotel rules, bad input) are MCP tool errors (isError=true) whose text starts with a code,
 * so the agent can explain them; successful calls return ok=true with the data.
 */
@Component
public class HotelMcpTools {

    static final String SOURCE = "mcp";
    private static final int MAX_NIGHTS = 30;

    private final KnowledgeController knowledge;
    private final AvailabilityService availability;
    private final IdentityService identity;
    private final ReservationRepository reservations;
    private final GuestRequestService requests;
    private final GuestRequestRepository requestRepository;
    private final Clock clock;

    public HotelMcpTools(KnowledgeController knowledge, AvailabilityService availability, IdentityService identity,
                         ReservationRepository reservations, GuestRequestService requests,
                         GuestRequestRepository requestRepository, Clock clock) {
        this.knowledge = knowledge;
        this.availability = availability;
        this.identity = identity;
        this.reservations = reservations;
        this.requests = requests;
        this.requestRepository = requestRepository;
        this.clock = clock;
    }

    /** Every tool answers in this shape. */
    public record McpResult(boolean ok, String code, String message, Object data) {

        static McpResult ok(String message, Object data) {
            return new McpResult(true, "OK", message, data);
        }

    }

    public record Booking(String reservationId, String guestFirstName, String roomNumber, String roomType,
                          LocalDate arrival, LocalDate departure, long nights, LocalTime checkoutTime,
                          String status, boolean breakfastIncluded) {
    }

    public record RequestInfo(Long requestId, String type, String status, String details, LocalTime time,
                              String decidedBy) {

        static RequestInfo of(GuestRequest q) {
            return new RequestInfo(q.getId(), q.getType().name(), q.getStatus().name(), q.getDetails(),
                    q.getRequestedCheckoutTime(), q.getDecidedBy());
        }
    }

    // ---------- Read-only tools ----------

    @McpTool(name = "get_hotel_handbook",
            description = "The Hotel Velaris guest handbook: opening hours, prices, services, rules. "
                    + "Answer guest questions only from this text.",
            annotations = @McpTool.McpAnnotations(title = "Hotel handbook", readOnlyHint = true,
                    destructiveHint = false, idempotentHint = true, openWorldHint = false))
    public McpResult getHotelHandbook() {
        return McpResult.ok("Hotel Velaris handbook", knowledge.knowledge().text());
    }

    @McpTool(name = "check_availability",
            description = "Free rooms per room type for a stay. Dates as YYYY-MM-DD. No prices.",
            annotations = @McpTool.McpAnnotations(title = "Check availability", readOnlyHint = true,
                    destructiveHint = false, idempotentHint = true, openWorldHint = false))
    public McpResult checkAvailability(
            @McpToolParam(description = "Arrival date, YYYY-MM-DD", required = true) String from,
            @McpToolParam(description = "Departure date, YYYY-MM-DD", required = true) String to,
            @McpToolParam(description = "Number of guests (1-6), default 2", required = false) Integer guests) {
        LocalDate arrival;
        LocalDate departure;
        try {
            arrival = LocalDate.parse(from);
            departure = LocalDate.parse(to);
        } catch (DateTimeParseException | NullPointerException e) {
            throw new McpRefusal("BAD_DATE", "Dates must be YYYY-MM-DD");
        }
        int people = guests == null ? 2 : guests;
        if (!arrival.isBefore(departure) || arrival.isBefore(LocalDate.now(clock))
                || ChronoUnit.DAYS.between(arrival, departure) > MAX_NIGHTS || people < 1 || people > 6) {
            throw new McpRefusal("BAD_REQUEST",
                    "Arrival must be today or later, departure after arrival, at most " + MAX_NIGHTS + " nights, 1-6 guests");
        }
        List<RoomTypeAvailability> free = availability.findAvailable(arrival, departure, people);
        return McpResult.ok(free.isEmpty() ? "No rooms free for these dates" : "Free rooms per type", free);
    }

    @McpTool(name = "get_my_booking",
            description = "The guest's own booking. Needs the last name and either the room number (guests in the hotel) "
                    + "or the reservation number (future stays).",
            annotations = @McpTool.McpAnnotations(title = "Get my booking", readOnlyHint = true,
                    destructiveHint = false, idempotentHint = true, openWorldHint = false))
    public McpResult getMyBooking(
            @McpToolParam(description = "Room number, for guests in the hotel", required = false) String roomNumber,
            @McpToolParam(description = "Reservation number such as R008, for future stays", required = false) String reservationId,
            @McpToolParam(description = "The guest's last name", required = true) String lastName) {
        VerificationResult v = identity.verify(roomNumber, reservationId, lastName);
        if (!v.verified()) {
            throw identityRefused();
        }
        Reservation r = reservations.findById(v.reservationId()).orElseThrow();
        return McpResult.ok("Booking found", new Booking(r.getId(), r.getGuest().getFirstName(), r.getRoom().getNumber(),
                r.getRoom().getTypeName(), r.getArrivalDate(), r.getDepartureDate(),
                ChronoUnit.DAYS.between(r.getArrivalDate(), r.getDepartureDate()), r.getCheckoutTime(),
                r.getStatus().name(), r.isBreakfastIncluded()));
    }

    @McpTool(name = "get_request_status",
            description = "Status of a request made earlier (for example whether reception approved a late check-out).",
            annotations = @McpTool.McpAnnotations(title = "Request status", readOnlyHint = true,
                    destructiveHint = false, idempotentHint = true, openWorldHint = false))
    public McpResult getRequestStatus(
            @McpToolParam(description = "The request number returned when the request was made", required = true) Long requestId,
            @McpToolParam(description = "The guest's last name", required = true) String lastName) {
        return requestRepository.findById(requestId == null ? -1L : requestId)
                .filter(q -> NameMatcher.sameName(q.getReservation().getGuest().getLastName(), lastName))
                .map(q -> McpResult.ok("Request " + q.getId() + " is " + q.getStatus(), RequestInfo.of(q)))
                .orElseThrow(() -> new McpRefusal("REQUEST_NOT_FOUND", "No request with this number for this guest"));
    }

    // ---------- Write tools (the hotel system applies its rules) ----------

    @McpTool(name = "request_housekeeping",
            description = "Sends housekeeping to the guest's room. Allowed items: towels, pillows, toiletries, bathrobe, "
                    + "baby_cot, cleaning. Done right away (no approval). Only for guests in the hotel.",
            annotations = @McpTool.McpAnnotations(title = "Request housekeeping", readOnlyHint = false,
                    destructiveHint = false, idempotentHint = true, openWorldHint = false))
    public McpResult requestHousekeeping(
            @McpToolParam(description = "Room number", required = false) String roomNumber,
            @McpToolParam(description = "Reservation number", required = false) String reservationId,
            @McpToolParam(description = "The guest's last name", required = true) String lastName,
            @McpToolParam(description = "Items, from the allowed list", required = true) List<String> items,
            @McpToolParam(description = "Optional key: the same key never creates a second request", required = false) String idempotencyKey) {
        VerificationResult v = identity.verify(roomNumber, reservationId, lastName);
        if (!v.verified()) {
            throw identityRefused();
        }
        try {
            GuestRequest q = requests.createHousekeeping(v.reservationId(), items, key(idempotencyKey), SOURCE);
            return McpResult.ok("Housekeeping will bring " + q.getDetails().replace('_', ' ') + " to room " + v.roomNumber(),
                    RequestInfo.of(q));
        } catch (BusinessRuleException e) {
            throw new McpRefusal(e.getCode(), e.getMessage());
        }
    }

    @McpTool(name = "request_late_checkout",
            description = "Asks reception for a late check-out (after 11:00, at the latest 18:00). Needs staff approval: "
                    + "the result is a request waiting for approval, not a confirmation. Check later with get_request_status.",
            annotations = @McpTool.McpAnnotations(title = "Request late check-out", readOnlyHint = false,
                    destructiveHint = false, idempotentHint = true, openWorldHint = false))
    public McpResult requestLateCheckout(
            @McpToolParam(description = "Room number", required = true) String roomNumber,
            @McpToolParam(description = "The guest's last name", required = true) String lastName,
            @McpToolParam(description = "Requested check-out time, HH:MM", required = true) String time,
            @McpToolParam(description = "Optional key: the same key never creates a second request", required = false) String idempotencyKey) {
        VerificationResult v = identity.verify(roomNumber, null, lastName);
        if (!v.verified()) {
            throw identityRefused();
        }
        LocalTime requested;
        try {
            requested = LocalTime.parse(time);
        } catch (DateTimeParseException | NullPointerException e) {
            throw new McpRefusal("BAD_TIME", "Time must be HH:MM");
        }
        try {
            GuestRequest q = requests.createLateCheckout(v.reservationId(), requested, key(idempotencyKey), SOURCE);
            return McpResult.ok("Waiting for approval by reception. Not confirmed yet.", RequestInfo.of(q));
        } catch (BusinessRuleException e) {
            throw new McpRefusal(e.getCode(), e.getMessage());
        }
    }

    @McpTool(name = "request_service",
            description = "Asks reception for a service that needs approval: PET (register a dog), EARLY_CHECKIN, "
                    + "AIRPORT_TRANSFER or TABLE_OR_SPA_BOOKING. The result is a request waiting for approval.",
            annotations = @McpTool.McpAnnotations(title = "Request a service", readOnlyHint = false,
                    destructiveHint = false, idempotentHint = true, openWorldHint = false))
    public McpResult requestService(
            @McpToolParam(description = "Room number, for guests in the hotel", required = false) String roomNumber,
            @McpToolParam(description = "Reservation number, for future stays", required = false) String reservationId,
            @McpToolParam(description = "The guest's last name", required = true) String lastName,
            @McpToolParam(description = "PET, EARLY_CHECKIN, AIRPORT_TRANSFER or TABLE_OR_SPA_BOOKING", required = true) String type,
            @McpToolParam(description = "What the guest asked for, in their words (date, time, flight, size of the dog...)", required = true) String details,
            @McpToolParam(description = "For EARLY_CHECKIN: arrival time HH:MM", required = false) String time,
            @McpToolParam(description = "Optional key: the same key never creates a second request", required = false) String idempotencyKey) {
        VerificationResult v = identity.verify(roomNumber, reservationId, lastName);
        if (!v.verified()) {
            throw identityRefused();
        }
        RequestType requestType;
        try {
            requestType = RequestType.valueOf(String.valueOf(type).trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new McpRefusal("UNKNOWN_TYPE", "Use PET, EARLY_CHECKIN, AIRPORT_TRANSFER or TABLE_OR_SPA_BOOKING");
        }
        LocalTime requested = null;
        if (time != null && !time.isBlank()) {
            try {
                requested = LocalTime.parse(time.trim());
            } catch (DateTimeParseException e) {
                throw new McpRefusal("BAD_TIME", "Time must be HH:MM");
            }
        }
        try {
            GuestRequest q = requests.createApprovalRequest(requestType, v.reservationId(), details, requested,
                    key(idempotencyKey), SOURCE);
            return McpResult.ok("Waiting for approval by reception. Not confirmed yet.", RequestInfo.of(q));
        } catch (BusinessRuleException e) {
            throw new McpRefusal(e.getCode(), e.getMessage());
        }
    }

    // ---------- Helpers ----------

    private static McpRefusal identityRefused() {
        return new McpRefusal("IDENTITY_NOT_CONFIRMED",
                "Could not confirm the booking. Ask the guest for their last name and room number (or reservation number).");
    }

    private static String key(String given) {
        return SOURCE + "-" + (given == null || given.isBlank() ? UUID.randomUUID() : given.trim());
    }
}
