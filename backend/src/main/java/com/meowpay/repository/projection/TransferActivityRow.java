package com.meowpay.repository.projection;

import com.meowpay.entity.TransferStatus;
import com.meowpay.exception.ErrorCode;

import java.time.Instant;
import java.util.UUID;

public record TransferActivityRow(
        UUID id,
        long fromCatId,
        String fromCatName,
        long toCatId,
        String toCatName,
        long amount,
        TransferStatus status,
        ErrorCode failureCode,
        Instant createdAt) {
}
