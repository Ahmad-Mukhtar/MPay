package com.meowpay.service.model;

import com.meowpay.util.RequestFingerprint;

/** A validated top-up request. The cat comes from the URL, so it is part of the fingerprint. */
public record TopUpCommand(long catId, long amount) {

    public String requestHash() {
        return RequestFingerprint.of(catId, amount);
    }
}
