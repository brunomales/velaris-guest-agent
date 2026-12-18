package com.velaris.pms.service;

/**
 * Session state returned to the agent.
 * attempted   = this call contained identity details and a check was made (or refused because locked)
 * verifiedNow = this call's check succeeded
 */
public record SessionView(
        String conversationId,
        boolean verified,
        String reservationId,
        String guestFirstName,
        int failedAttempts,
        boolean locked,
        boolean attempted,
        boolean verifiedNow) {
}
