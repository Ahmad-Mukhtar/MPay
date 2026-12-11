package com.meowpay.transfer;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.meowpay.common.error.ErrorCode;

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

    static TransferResponse from(Transfer transfer) {
        return new TransferResponse(transfer.getId(), transfer.getFromCatId(), transfer.getToCatId(),
                transfer.getAmount(), transfer.getStatus(), transfer.getFailureCode(), transfer.getCreatedAt());
    }
}
