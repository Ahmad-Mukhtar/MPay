package com.meowpay.util;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.stream.Collectors;
import java.util.stream.LongStream;

/** SHA-256 (hex) of a request's fields, used to detect an idempotency key reused for a different payload. */
public final class RequestFingerprint {

    private RequestFingerprint() {
    }

    public static String of(long... fields) {
        String canonical = LongStream.of(fields).mapToObj(Long::toString).collect(Collectors.joining("|"));
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is required by every Java platform", e);
        }
    }
}
