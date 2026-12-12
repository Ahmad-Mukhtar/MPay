package com.meowpay.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.meowpay.entity.TransferStatus;
import com.meowpay.exception.ErrorCode;

import java.time.Instant;
import java.util.UUID;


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
