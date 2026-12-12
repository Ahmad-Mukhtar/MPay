package com.meowpay.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record TransferRequest(
        @NotNull @Positive Long fromCatId,
        @NotNull @Positive Long toCatId,
        @NotNull @Positive Long amount) {
}
