package com.meowpay.transfer;

import com.meowpay.common.error.ErrorCode;
import com.meowpay.common.error.MeowPayException;

import java.util.regex.Pattern;

/**
 * Client-chosen key that makes POST /api/transfers safe to retry. Our UI sends a UUID; we
 * accept any short printable ASCII token so other clients are not forced into one format.
 */
public record IdempotencyKey(String value) {

    /** Matches transfers.idempotency_key VARCHAR(64). */
    static final int MAX_LENGTH = 64;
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
