package com.meowpay.repository.projection;

import com.meowpay.entity.TransferStatus;
import com.meowpay.exception.ErrorCode;

import java.time.Instant;
import java.util.UUID;

/** A transfer joined with both cats' names (deleted cats included), read for the activity feed. */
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
