package com.meowpay.service.model;

import com.meowpay.dto.response.TransferResponse;
import com.meowpay.entity.TransferStatus;

/**
 * Result of a transfer request. {@code replayed} is true when an earlier request with the same
 * idempotency key already decided this outcome and we are just returning it again.
 */
public record TransferOutcome(TransferResponse transfer, boolean replayed) {

    public boolean declined() {
        return transfer.status() == TransferStatus.DECLINED;
    }
}
