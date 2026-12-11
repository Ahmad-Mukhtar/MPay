package com.meowpay.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * Request body for POST /api/cats/{catId}/withdrawals. No upper cap here: the cat's balance is
 * the limit, and that is checked under the row lock.
 */
public record WithdrawalRequest(@NotNull @Positive Long amount) {
}
