package com.meowpay.repository.projection;

import com.meowpay.entity.TransferStatus;
import com.meowpay.exception.ErrorCode;

import java.time.Instant;
import java.util.UUID;

public record WithdrawalActivityRow(
        UUID id,
        long catId,
        String catName,
        long amount,
        TransferStatus status,
        ErrorCode failureCode,
        Instant createdAt) {
}
