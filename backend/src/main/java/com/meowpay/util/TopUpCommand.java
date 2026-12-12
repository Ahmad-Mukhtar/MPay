package com.meowpay.util;

public record TopUpCommand(long catId, long amount) {

    public String requestHash() {
        return RequestFingerprint.of(catId, amount);
    }
}
