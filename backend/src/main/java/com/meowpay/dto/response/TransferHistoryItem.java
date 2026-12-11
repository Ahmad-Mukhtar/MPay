package com.meowpay.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.meowpay.entity.TransferStatus;
import com.meowpay.exception.ErrorCode;

import java.time.Instant;
import java.util.UUID;

/** One line of a cat's history, with both cats' names so the UI needs no extra lookups. */
public record TransferHistoryItem(
        UUID id,
        long fromCatId,
        String fromCatName,
        long toCatId,
        String toCatName,
        long amount,
        TransferStatus status,
        @JsonInclude(JsonInclude.Include.NON_NULL) ErrorCode failureCode,
        Instant createdAt) {
}
