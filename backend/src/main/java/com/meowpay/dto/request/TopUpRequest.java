package com.meowpay.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record TopUpRequest(
        @NotNull @Positive @Max(TopUpRequest.MAX_AMOUNT) Long amount) {

    public static final long MAX_AMOUNT = 1_000_000;
}
