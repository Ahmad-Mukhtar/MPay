package com.meowpay.service.model;

import com.meowpay.exception.ErrorCode;
import com.meowpay.exception.MeowPayException;

import java.util.regex.Pattern;

/**
 * Client-chosen key that makes a money-moving POST safe to retry. Our UI sends a UUID; we
 * accept any short printable ASCII token so other clients are not forced into one format.
 */
public record IdempotencyKey(String value) {

    /** Matches the VARCHAR(64) idempotency_key columns. */
    public static final int MAX_LENGTH = 64;
    private static final Pattern PRINTABLE_ASCII = Pattern.compile("[\\x21-\\x7E]+");

    public static IdempotencyKey of(String raw) {
        if (raw == null || raw.isBlank()) {
            throw invalid("Idempotency-Key header is required");
        }
        if (raw.length() > MAX_LENGTH || !PRINTABLE_ASCII.matcher(raw).matches()) {
            throw invalid("Idempotency-Key must be 1-" + MAX_LENGTH + " printable ASCII characters");
        }
        return new IdempotencyKey(raw);
    }

    private static MeowPayException invalid(String detail) {
        return new MeowPayException(ErrorCode.INVALID_IDEMPOTENCY_KEY, detail);
    }
}
