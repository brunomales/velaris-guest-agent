package com.velaris.pms.dashboard;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.velaris.pms.dashboard.DashboardViews.Check;
import com.velaris.pms.dashboard.DashboardViews.GuestItem;
import com.velaris.pms.dashboard.DashboardViews.LogItem;
import com.velaris.pms.dashboard.DashboardViews.Overview;
import com.velaris.pms.dashboard.DashboardViews.RequestDetail;
import com.velaris.pms.dashboard.DashboardViews.RequestItem;
import com.velaris.pms.dashboard.DashboardViews.ResultFile;
import com.velaris.pms.dashboard.DashboardViews.TestRun;
import com.velaris.pms.domain.AuditEntry;
import com.velaris.pms.domain.GuestRequest;
import com.velaris.pms.domain.RequestStatus;
import com.velaris.pms.domain.RequestType;
import com.velaris.pms.domain.Reservation;
import com.velaris.pms.domain.ReservationStatus;
import com.velaris.pms.repository.AuditEntryRepository;
import com.velaris.pms.repository.GuestRequestRepository;
import com.velaris.pms.repository.ReservationRepository;
import com.velaris.pms.repository.RoomRepository;
import com.velaris.pms.service.BusinessRuleException;
import com.velaris.pms.service.LateCheckoutCheck;
import com.velaris.pms.service.LateCheckoutService;

import tools.jackson.databind.ObjectMapper;

/**
 * Read model for the staff dashboard: one call returns everything the overview shows.
 * Decisions (approve / reject) still go through GuestRequestService, so the same rules apply
 * whether staff click in Telegram or on the dashboard.
 */
@Service
public class DashboardService {

    private static final Logger log = LoggerFactory.getLogger(DashboardService.class);
    private static final int LOG_SIZE = 40;
    private static final int RECENT_REQUESTS = 10;
    private static final int MAX_TEST_RUNS = 20;
    private static final Set<String> STAFF_DECISIONS = Set.of("ESCALATE", "ESCALATE_URGENT", "LOCKED");
    private static final Map<RequestType, String> POLICY_ACTIONS = Map.of(
            RequestType.PET, "register_pet",
            RequestType.EARLY_CHECKIN, "early_checkin",
            RequestType.AIRPORT_TRANSFER, "airport_transfer",
            RequestType.TABLE_OR_SPA_BOOKING, "table_or_spa_booking");

    private final Clock clock;
    private final RoomRepository rooms;
    private final ReservationRepository reservations;
    private final GuestRequestRepository requests;
    private final AuditEntryRepository auditEntries;
    private final LateCheckoutService lateCheckout;
    private final ObjectMapper mapper;
    private final Path resultsDir;
    private final EscalationService escalations;

    public DashboardService(Clock clock, RoomRepository rooms, ReservationRepository reservations,
                            GuestRequestRepository requests, AuditEntryRepository auditEntries,
                            LateCheckoutService lateCheckout, ObjectMapper mapper,
                            @Value("${hotel.test-results-dir:../tests/results}") String resultsDir,
                            EscalationService escalations) {
        this.clock = clock;
        this.rooms = rooms;
        this.reservations = reservations;
        this.requests = requests;
        this.auditEntries = auditEntries;
        this.lateCheckout = lateCheckout;
        this.mapper = mapper;
        this.resultsDir = Path.of(resultsDir);
        this.escalations = escalations;
    }

    @Transactional(readOnly = true)
    public Overview overview() {
        LocalDate today = LocalDate.now(clock);
        Instant now = Instant.now(clock);

        List<GuestRequest> all = requests.findAllByOrderByCreatedAtDesc();
        List<RequestItem> pending = all.stream()
                .filter(q -> q.getStatus() == RequestStatus.PENDING_APPROVAL)
                .sorted(Comparator.comparing(GuestRequest::getCreatedAt))
                .map(q -> toItem(q, now))
                .toList();
        List<RequestItem> recent = all.stream()
                .filter(q -> q.getStatus() != RequestStatus.PENDING_APPROVAL && q.getStatus() != RequestStatus.OPEN)
                .limit(RECENT_REQUESTS)
                .map(q -> toItem(q, now))
                .toList();
        List<RequestItem> housekeeping = all.stream()
                .filter(q -> q.getType() == RequestType.HOUSEKEEPING && q.getStatus() == RequestStatus.OPEN)
                .sorted(Comparator.comparing(GuestRequest::getCreatedAt))
                .map(q -> toItem(q, now))
                .toList();
        long openHousekeeping = housekeeping.size();

        List<LogItem> logItems = auditEntries.findAllByOrderByIdDesc(PageRequest.of(0, LOG_SIZE)).stream()
                .map(DashboardService::toLogItem)
                .toList();
        List<LogItem> passedToStaff = escalations.open();

        List<GuestItem> guests = reservations.findByStatus(ReservationStatus.CHECKED_IN).stream()
                .sorted(Comparator.comparing((Reservation r) -> r.getRoom().getNumber()))
                .map(r -> new GuestItem(
                        r.getRoom().getNumber(),
                        r.getGuest().getFirstName() + " " + r.getGuest().getLastName(),
                        r.getGuest().isVip(),
                        r.getId(),
                        r.getDepartureDate(),
                        relative(today, r.getDepartureDate()),
                        r.getCheckoutTime().toString()))
                .toList();

        Instant startOfToday = today.atStartOfDay(clock.getZone()).toInstant();
        long passedToStaffToday = auditEntries.findByActionAndTimestampGreaterThanEqual("AGENT_DECISION", startOfToday)
                .stream()
                .map(DashboardService::toLogItem)
                .filter(DashboardService::passedToStaff)
                .count();

        return new Overview(today.toString(), rooms.count(), guests.size(), pending.size(), openHousekeeping,
                passedToStaffToday,
                pending, housekeeping, recent, passedToStaff, logItems, guests, testRuns());
    }

    /** One request with the checks behind the agent's decision, evaluated again now. */
    @Transactional(readOnly = true)
    public RequestDetail detail(Long id) {
        GuestRequest q = requests.findById(id)
                .orElseThrow(() -> BusinessRuleException.notFound("REQUEST_NOT_FOUND", "Request not found"));
        Reservation r = q.getReservation();
        LocalDate today = LocalDate.now(clock);
        boolean inHouse = r.getStatus() == ReservationStatus.CHECKED_IN;
        String room = r.getRoom().getNumber();

        List<Check> checks = new ArrayList<>();
        String rule;
        String price = null;
        if (q.getType() == RequestType.LATE_CHECKOUT) {
            rule = "late_checkout: staff approval required (APPROVAL)";
            LocalTime t = q.getRequestedCheckoutTime();
            LateCheckoutCheck check = lateCheckout.check(r);
            checks.add(Check.of("Request created by the agent after the identity check", q.getConversationId() != null));
            checks.add(Check.of("Guest is in house, departure " + relative(today, r.getDepartureDate()), inHouse));
            checks.add(Check.of("Room " + room + " has no arrival on the departure day",
                    !"ROOM_BOOKED_ON_DEPARTURE_DAY".equals(check.reason())));
            checks.add(Check.of("Requested time " + t + " is after 11:00 and at the latest 18:00",
                    t != null && t.isAfter(LocalTime.of(11, 0)) && !t.isAfter(LocalTime.of(18, 0))));
            if (t != null) {
                price = t.isAfter(LocalTime.of(14, 0))
                        ? "50% of the room rate (EUR " + (r.getRoom().getBaseRateEur() / 2) + " at the base rate)"
                        : "EUR 50";
            }
        } else if (q.getType() == RequestType.HOUSEKEEPING) {
            rule = "housekeeping_request: done by the agent without approval (AUTO)";
            checks.add(Check.of("Only allowed items: " + q.getDetails(), true));
            checks.add(Check.of("Guest is in house", inHouse));
        } else {
            rule = POLICY_ACTIONS.get(q.getType()) + ": staff approval required (APPROVAL)";
            boolean active = r.getStatus() == ReservationStatus.CHECKED_IN || r.getStatus() == ReservationStatus.CONFIRMED;
            checks.add(Check.of("Request created by the agent after the identity check", q.getConversationId() != null));
            checks.add(Check.of("Booking is active (" + r.getStatus().name().toLowerCase() + ")", active));
            switch (q.getType()) {
                case PET -> {
                    checks.add(Check.info("Hotel rule: dogs up to 10 kg, EUR 30 per night. Confirm the dog's size with the guest."));
                    price = "EUR 30 per night";
                }
                case EARLY_CHECKIN -> {
                    checks.add(Check.of("Arrival " + relative(today, r.getArrivalDate()) + ", not yet checked in",
                            r.getStatus() == ReservationStatus.CONFIRMED));
                    checks.add(Check.info("Rooms are ready from 15:00. Check with housekeeping that room "
                            + room + " is ready" + (q.getRequestedCheckoutTime() == null ? "." : " by " + q.getRequestedCheckoutTime() + ".")));
                }
                case AIRPORT_TRANSFER -> {
                    checks.add(Check.info("Needs 24 hours notice. Check date, time and flight in the guest's words above."));
                    price = "EUR 90 one way (up to 3 people), minivan EUR 130";
                }
                case TABLE_OR_SPA_BOOKING -> checks.add(Check.info("Check availability with the restaurant or the spa."));
                default -> { }
            }
        }

        List<LogItem> history = auditEntries.findTop20ByReservationIdOrderByIdDesc(r.getId()).stream()
                .map(DashboardService::toLogItem)
                .toList();

        return new RequestDetail(toItem(q, Instant.now(clock)), r.getRoom().getTypeName(),
                relative(today, r.getDepartureDate()), r.isBreakfastIncluded(), r.getRatePlan(), r.getChannel(),
                price, rule, checks, history);
    }

    // ---------- Helpers ----------

    private static RequestItem toItem(GuestRequest q, Instant now) {
        Reservation r = q.getReservation();
        return new RequestItem(
                q.getId(),
                q.getType().name(),
                q.getStatus().name(),
                r.getId(),
                r.getRoom().getNumber(),
                r.getGuest().getFirstName() + " " + r.getGuest().getLastName(),
                r.getGuest().isVip(),
                q.getDetails(),
                q.getRequestedCheckoutTime() == null ? null : q.getRequestedCheckoutTime().toString(),
                q.getCreatedAt(),
                Math.max(0, Duration.between(q.getCreatedAt(), now).toMinutes()),
                q.getDecidedBy(),
                q.getDecidedAt(),
                q.getDecisionNote(),
                source(q.getConversationId()));
    }

    /** Agent decisions keep their details as "key=value, key=value"; the conversation ID is shortened. */
    static LogItem toLogItem(AuditEntry e) {
        boolean agentDecision = "AGENT_DECISION".equals(e.getAction());
        Map<String, String> d = agentDecision ? parseDetails(e.getDetails()) : Map.of();
        return new LogItem(
                e.getId(),
                e.getTimestamp(),
                e.getActor(),
                e.getAction(),
                e.getReservationId(),
                e.getRequestId(),
                e.getOutcome(),
                d.get("intent"),
                d.get("category"),
                mask(d.get("conversation")),
                agentDecision ? null : e.getDetails(),
                staffAlerted(e.getOutcome(), d),
                "true".equals(d.get("urgent")));
    }

    /** Agent decisions that a person has to follow up in the Telegram staff group. */
    static boolean passedToStaff(LogItem item) {
        return "AGENT_DECISION".equals(item.action()) && item.staffAlert();
    }

    /**
     * Did the agent alert staff? The agent says so itself ("staffAlert=true"). Older entries without
     * that field are judged by their decision. Late check-outs are left out: they are listed as requests.
     */
    private static boolean staffAlerted(String outcome, Map<String, String> d) {
        if ("late_checkout".equals(d.get("intent"))) {
            return false;
        }
        if (d.containsKey("staffAlert")) {
            return "true".equals(d.get("staffAlert"));
        }
        return STAFF_DECISIONS.contains(outcome) || "REQUEST_APPROVAL".equals(outcome);
    }

    private static Map<String, String> parseDetails(String details) {
        Map<String, String> map = new HashMap<>();
        if (details == null) {
            return map;
        }
        for (String part : details.split(", ")) {
            int eq = part.indexOf('=');
            if (eq > 0) {
                map.put(part.substring(0, eq).trim(), part.substring(eq + 1).trim());
            }
        }
        return map;
    }

    private static String mask(String conversationId) {
        if (conversationId == null || conversationId.length() <= 7) {
            return conversationId;
        }
        return conversationId.substring(0, 3) + "…" + conversationId.substring(conversationId.length() - 4);
    }

    /** Where the request came from: the Telegram agent, another agent through MCP, or unknown. */
    static String source(String conversationId) {
        if (conversationId == null) {
            return "unknown";
        }
        return conversationId.startsWith("tg-") ? "telegram" : conversationId.equals("mcp") ? "mcp" : "other";
    }

    /** "today", "tomorrow", "yesterday", "in 3 days", "3 days ago". */
    private static String relative(LocalDate today, LocalDate date) {
        long d = ChronoUnit.DAYS.between(today, date);
        if (d == 0) return "today";
        if (d == 1) return "tomorrow";
        if (d == -1) return "yesterday";
        return d > 0 ? "in " + d + " days" : (-d) + " days ago";
    }

    /** Summaries of the test runs in tests/results/ (newest first). A broken file is skipped, not fatal. */
    private List<TestRun> testRuns() {
        if (!Files.isDirectory(resultsDir)) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(resultsDir)) {
            return files
                    .filter(p -> p.getFileName().toString().endsWith(".json"))
                    .map(this::readRun)
                    .filter(run -> run != null)
                    .sorted(Comparator.comparing(TestRun::date, Comparator.nullsLast(Comparator.reverseOrder())))
                    .limit(MAX_TEST_RUNS)
                    .toList();
        } catch (IOException e) {
            log.warn("Could not list test results: {}", e.getMessage());
            return List.of();
        }
    }

    private TestRun readRun(Path file) {
        try {
            ResultFile f = mapper.readValue(Files.readString(file), ResultFile.class);
            if (f == null || f.summary() == null) {
                return null;
            }
            var s = f.summary();
            return new TestRun(s.label(), s.runId(), s.date(), s.cases(), s.casesPassed(),
                    s.intentAccuracy(), s.medianSeconds());
        } catch (IOException | RuntimeException e) {
            log.warn("Skipping test result {}: {}", file.getFileName(), e.getMessage());
            return null;
        }
    }
}
