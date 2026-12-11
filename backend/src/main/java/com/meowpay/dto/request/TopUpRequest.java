package com.meowpay.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * Request body for POST /api/cats/{catId}/top-ups. The per-request cap keeps a typo from adding
 * a fortune and keeps balances far away from {@code long} overflow.
 */
public record TopUpRequest(
        @NotNull @Positive @Max(TopUpRequest.MAX_AMOUNT) Long amount) {

    public static final long MAX_AMOUNT = 1_000_000;
}
