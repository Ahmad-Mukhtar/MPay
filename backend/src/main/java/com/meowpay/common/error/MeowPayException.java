package com.meowpay.common.error;

/**
 * An expected, client-facing failure. The handler turns it into a problem-details response
 * carrying {@link #getCode()}; it is never logged as an error because nothing went wrong
 * on our side.
 */
public class MeowPayException extends RuntimeException {

    private final ErrorCode code;

    public MeowPayException(ErrorCode code, String detail) {
        super(detail);
        this.code = code;
    }

    public ErrorCode getCode() {
        return code;
    }
}
