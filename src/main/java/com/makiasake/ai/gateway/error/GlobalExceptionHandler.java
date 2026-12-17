package com.makiasake.ai.gateway.error;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(GovernanceViolationException.class)
    ResponseEntity<ErrorEnvelope> handleGovernanceViolation(GovernanceViolationException ex) {
        var body = new ErrorEnvelope(new ErrorDetail("governance_violation", ex.getCode(), ex.getMessage()));
        return ResponseEntity.status(ex.getStatus()).body(body);
    }

    record ErrorEnvelope(ErrorDetail error) {
    }

    record ErrorDetail(String type, String code, String message) {
    }
}
