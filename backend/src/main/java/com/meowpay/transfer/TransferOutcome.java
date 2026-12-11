package com.meowpay.transfer;

/**
 * Result of a transfer request. {@code replayed} is true when an earlier request with the same
 * idempotency key already decided this outcome and we are just returning it again.
 */
public record TransferOutcome(TransferResponse transfer, boolean replayed) {

    public boolean declined() {
        return transfer.status() == TransferStatus.DECLINED;
    }
}
