package com.meowpay.exception;

import org.springframework.http.HttpStatus;

/**
 * Stable, machine-readable error codes. Clients (our UI included) switch on {@code code},
 * never on the human-readable title or detail, so these names are part of the API contract.
 */
public enum ErrorCode {

    VALIDATION_FAILED(HttpStatus.BAD_REQUEST, "Request validation failed"),
    MALFORMED_REQUEST(HttpStatus.BAD_REQUEST, "Malformed request"),
    INVALID_IDEMPOTENCY_KEY(HttpStatus.BAD_REQUEST, "Missing or invalid Idempotency-Key header"),
    INVALID_CAT_NAME(HttpStatus.BAD_REQUEST, "Invalid cat name"),
    UNSUPPORTED_REQUEST(HttpStatus.BAD_REQUEST, "Unsupported request"),
    CAT_NOT_FOUND(HttpStatus.NOT_FOUND, "Cat not found"),
    IDEMPOTENCY_CONFLICT(HttpStatus.CONFLICT, "Idempotency key already used with a different request"),
    CAT_NAME_TAKEN(HttpStatus.CONFLICT, "Cat name already taken"),
    CAT_HAS_BALANCE(HttpStatus.CONFLICT, "Cat still has treats"),
    SELF_TRANSFER(HttpStatus.UNPROCESSABLE_ENTITY, "A cat cannot send treats to itself"),
    INSUFFICIENT_FUNDS(HttpStatus.UNPROCESSABLE_ENTITY, "Insufficient funds"),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "Internal error");

    private final HttpStatus status;
    private final String title;

    ErrorCode(HttpStatus status, String title) {
        this.status = status;
        this.title = title;
    }

    public HttpStatus status() {
        return status;
    }

    public String title() {
        return title;
    }
}
