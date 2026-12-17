package com.velaris.pms.service;

import org.springframework.http.HttpStatus;

/**
 * A request broke a business rule. "code" is machine-readable so the agent (n8n)
 * can react to it, e.g. ROOM_BOOKED_ON_DEPARTURE_DAY -> politely decline, offer luggage storage.
 */
public class BusinessRuleException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    public BusinessRuleException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public static BusinessRuleException badRequest(String code, String message) {
        return new BusinessRuleException(HttpStatus.BAD_REQUEST, code, message);
    }

    public static BusinessRuleException notFound(String code, String message) {
        return new BusinessRuleException(HttpStatus.NOT_FOUND, code, message);
    }

    public static BusinessRuleException conflict(String code, String message) {
        return new BusinessRuleException(HttpStatus.CONFLICT, code, message);
    }

    public HttpStatus getStatus() { return status; }
    public String getCode() { return code; }
}
