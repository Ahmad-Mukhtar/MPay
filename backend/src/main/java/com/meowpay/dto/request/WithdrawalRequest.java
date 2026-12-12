package com.meowpay.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;


public record WithdrawalRequest(@NotNull @Positive Long amount) {
}
