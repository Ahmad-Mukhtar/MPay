package com.meowpay.transfer;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * Request body for POST /api/transfers. Boxed types so a missing field is reported as
 * "must not be null" instead of silently becoming 0.
 */
public record TransferRequest(
        @NotNull @Positive Long fromCatId,
        @NotNull @Positive Long toCatId,
        @NotNull @Positive Long amount) {

    TransferCommand toCommand() {
        return new TransferCommand(fromCatId, toCatId, amount);
    }
}
