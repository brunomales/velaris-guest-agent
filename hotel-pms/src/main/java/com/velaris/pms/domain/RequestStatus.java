package com.velaris.pms.domain;

public enum RequestStatus {
    OPEN,               // created automatically, staff just carry it out (e.g. towels)
    PENDING_APPROVAL,   // waits for a staff decision (e.g. late check-out)
    APPROVED,
    REJECTED,
    DONE                // housekeeping carried out by staff
}
