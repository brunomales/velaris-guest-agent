package com.velaris.pms.api;

import java.time.Instant;
import java.time.LocalTime;

import com.velaris.pms.domain.GuestRequest;

public record GuestRequestView(
        Long id,
        String reservationId,
        String roomNumber,
        String guestName,
        boolean vip,
        String type,
        String status,
        String details,
        LocalTime requestedCheckoutTime,
        Instant createdAt,
        String decidedBy,
        Instant decidedAt,
        String decisionNote,
        String conversationId) {

    static GuestRequestView from(GuestRequest q) {
        var r = q.getReservation();
        return new GuestRequestView(
                q.getId(),
                r.getId(),
                r.getRoom().getNumber(),
                r.getGuest().getFirstName() + " " + r.getGuest().getLastName(),
                r.getGuest().isVip(),
                q.getType().name(),
                q.getStatus().name(),
                q.getDetails(),
                q.getRequestedCheckoutTime(),
                q.getCreatedAt(),
                q.getDecidedBy(),
                q.getDecidedAt(),
                q.getDecisionNote(),
                q.getConversationId());
    }
}
