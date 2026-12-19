package com.velaris.pms.domain;

public enum RequestType {
    HOUSEKEEPING,
    LATE_CHECKOUT,
    // Need staff approval; the hotel system records them, staff decide (policy: APPROVAL)
    PET,
    EARLY_CHECKIN,
    AIRPORT_TRANSFER,
    TABLE_OR_SPA_BOOKING;

    /** Requests that wait for a staff decision. */
    public boolean needsApproval() {
        return this != HOUSEKEEPING;
    }
}