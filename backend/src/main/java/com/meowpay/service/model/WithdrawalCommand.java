package com.meowpay.service.model;

import com.meowpay.util.RequestFingerprint;

/** A validated withdrawal request. The cat comes from the URL, so it is part of the fingerprint. */
public record WithdrawalCommand(long catId, long amount) {

    public String requestHash() {
        return RequestFingerprint.of(catId, amount);
    }
}
