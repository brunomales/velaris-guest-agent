package com.velaris.pms.api;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.velaris.pms.service.BusinessRuleException;

/** Turns rule violations into JSON: {"error":"ROOM_BOOKED_ON_DEPARTURE_DAY","message":"..."} */
@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(BusinessRuleException.class)
    public ResponseEntity<ApiError> handle(BusinessRuleException e) {
        return ResponseEntity.status(e.getStatus()).body(new ApiError(e.getCode(), e.getMessage()));
    }

    public record ApiError(String error, String message) {
    }
}
