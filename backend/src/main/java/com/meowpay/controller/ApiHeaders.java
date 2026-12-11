package com.meowpay.controller;

/** HTTP headers shared by the money-moving endpoints. */
public final class ApiHeaders {

    public static final String IDEMPOTENCY_KEY = "Idempotency-Key";
    /** Set to {@code true} when a response repeats the stored result of an earlier request. */
    public static final String IDEMPOTENT_REPLAYED = "Idempotent-Replayed";

    private ApiHeaders() {
    }
}
