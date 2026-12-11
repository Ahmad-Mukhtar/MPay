package com.meowpay.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.meowpay.entity.TransferStatus;
import com.meowpay.exception.ErrorCode;

import java.time.Instant;
import java.util.UUID;

public record TransferResponse(
        UUID id,
        long fromCatId,
        long toCatId,
        long amount,
        TransferStatus status,
        @JsonInclude(JsonInclude.Include.NON_NULL) ErrorCode failureCode,
        Instant createdAt) {
}
