package com.meowpay.util;

public record WithdrawalCommand(long catId, long amount) {

    public String requestHash() {
        return RequestFingerprint.of(catId, amount);
    }
}
