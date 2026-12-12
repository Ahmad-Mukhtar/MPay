package com.meowpay.entity;

/**
 * Column types for idempotency keys and request hashes. Binary collation on purpose: MySQL's
 * default collation is case-insensitive, which would make "Key-ABC" and "key-abc" the same key
 * and replay one client's request to another.
 */
final class IdempotencyColumns {

    static final String KEY = "varchar(64) character set ascii collate ascii_bin";
    static final String HASH = "char(64) character set ascii collate ascii_bin";

    private IdempotencyColumns() {
    }
}
