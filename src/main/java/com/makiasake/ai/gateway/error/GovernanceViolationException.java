package com.makiasake.ai.gateway.error;

import org.springframework.http.HttpStatus;

public class GovernanceViolationException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    public GovernanceViolationException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }

}
