package com.meowpay.transfer;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** A validated transfer request, independent of the HTTP layer. */
public record TransferCommand(long fromCatId, long toCatId, long amount) {

    /**
     * Fingerprint of the payload, stored next to the idempotency key. A retry must produce the
     * same hash; a different hash under the same key means the client reused a key for a
     * different transfer, which we reject rather than guess.
     */
    String requestHash() {
        String canonical = fromCatId + "|" + toCatId + "|" + amount;
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is required by every Java platform", e);
        }
    }
}
