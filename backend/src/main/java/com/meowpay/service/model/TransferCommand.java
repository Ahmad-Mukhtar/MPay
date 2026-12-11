package com.meowpay.service.model;

import com.meowpay.util.RequestFingerprint;

/** A validated transfer request, independent of the HTTP layer. */
public record TransferCommand(long fromCatId, long toCatId, long amount) {

    /**
     * Fingerprint of the payload, stored next to the idempotency key. A retry must produce the
     * same hash; a different hash under the same key means the client reused a key for a
     * different transfer, which we reject rather than guess.
     */
    public String requestHash() {
        return RequestFingerprint.of(fromCatId, toCatId, amount);
    }
}
