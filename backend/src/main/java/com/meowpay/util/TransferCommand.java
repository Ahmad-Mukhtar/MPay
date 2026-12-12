package com.meowpay.util;

public record TransferCommand(long fromCatId, long toCatId, long amount) {


    public String requestHash() {
        return RequestFingerprint.of(fromCatId, toCatId, amount);
    }
}
