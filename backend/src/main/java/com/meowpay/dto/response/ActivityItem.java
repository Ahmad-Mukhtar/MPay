package com.meowpay.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.meowpay.entity.TransferStatus;
import com.meowpay.exception.ErrorCode;

import java.time.Instant;
import java.util.UUID;

/**
 * One line of a cat's activity, with names so the UI needs no extra lookups. A top-up has no
 * sender ({@code fromCatId}/{@code fromCatName} are omitted) and is always COMPLETED.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ActivityItem(
        ActivityType type,
        UUID id,
        Long fromCatId,
        String fromCatName,
        long toCatId,
        String toCatName,
        long amount,
        TransferStatus status,
        ErrorCode failureCode,
        Instant createdAt) {
}
