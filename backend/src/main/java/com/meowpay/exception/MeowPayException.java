package com.meowpay.exception;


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
