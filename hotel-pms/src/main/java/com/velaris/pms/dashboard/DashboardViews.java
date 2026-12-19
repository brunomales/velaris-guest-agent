package com.velaris.pms.dashboard;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** What the staff dashboard receives. Staff see more than the agent (they are verified people), but still no emails. */
public final class DashboardViews {

    private DashboardViews() {
    }

    public record Overview(
            String today,
            long rooms,
            long inHouse,
            long pendingCount,
            long openHousekeeping,
            long passedToStaffToday,
            List<RequestItem> pending,
            List<RequestItem> housekeeping,
            List<RequestItem> recent,
            List<LogItem> passedToStaff,
            List<LogItem> log,
            List<GuestItem> guests,
            List<TestRun> tests) {
    }

    public record RequestItem(
            Long id,
            String type,
            String status,
            String reservationId,
            String roomNumber,
            String guestName,
            boolean vip,
            String details,
            String requestedTime,
            Instant createdAt,
            long waitingMinutes,
            String decidedBy,
            Instant decidedAt,
            String decisionNote,
            String source) {
    }

    /** One audit entry. For agent decisions the intent and policy category are taken out of the details. */
    public record LogItem(
            Long id,
            Instant time,
            String actor,
            String action,
            String reservationId,
            Long requestId,
            String outcome,
            String intent,
            String category,
            String conversation,
            String details,
            boolean staffAlert,
            boolean urgent) {
    }

    public record GuestItem(
            String room,
            String name,
            boolean vip,
            String reservationId,
            LocalDate departure,
            String departureRelative,
            String checkoutTime) {
    }

    /** One line of "What the agent checked". info = a reminder for staff, not something the system can check. */
    public record Check(String label, boolean ok, boolean info) {

        public static Check of(String label, boolean ok) {
            return new Check(label, ok, false);
        }

        public static Check info(String label) {
            return new Check(label, true, true);
        }
    }

    public record RequestDetail(
            RequestItem request,
            String roomType,
            String departureRelative,
            boolean breakfastIncluded,
            String ratePlan,
            String channel,
            String price,
            String rule,
            List<Check> checks,
            List<LogItem> history) {
    }

    public record DecisionResult(String status, boolean guestNotified) {
    }

    /** Something the agent passed to staff, with what staff have done about it on the dashboard. */
    public record EscalationDetail(
            LogItem item,
            String guestName,
            String roomNumber,
            boolean vip,
            boolean handled,
            List<StaffReply> replies,
            String guestMessage,
            Instant messageExpiresAt) {
    }

    public record StaffReply(Instant time, String by, String text, boolean delivered) {
    }

    public record EscalationResult(boolean handled, boolean guestNotified) {
    }

    public record TestRun(
            String label,
            String runId,
            String date,
            int cases,
            int casesPassed,
            String intentAccuracy,
            double medianSeconds) {
    }

    /** The "summary" part of a file in tests/results/ (written by tests/run.js). */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ResultFile(Summary summary) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Summary(String label, String runId, String date, int cases, int casesPassed,
                   String intentAccuracy, double medianSeconds) {
    }
}
