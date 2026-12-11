package com.meowpay.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.meowpay.entity.TransferStatus;
import com.meowpay.exception.ErrorCode;

import java.time.Instant;
import java.util.UUID;

/**
 * One line of a cat's activity, with names so the UI needs no extra lookups. A top-up has only
 * a receiving cat ({@code to*}) and is always COMPLETED; a withdrawal has only a giving cat
 * ({@code from*}) and can be DECLINED like a transfer. Absent fields are omitted.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ActivityItem(
        ActivityType type,
        UUID id,
        Long fromCatId,
        String fromCatName,
        Long toCatId,
        String toCatName,
        long amount,
        TransferStatus status,
        ErrorCode failureCode,
        Instant createdAt) {
}
