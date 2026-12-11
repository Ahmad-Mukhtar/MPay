package com.meowpay.entity;

public enum EntryType {
    /** Seeded starting balance. */
    OPENING,
    /** Treats added by the cat's human. */
    TOP_UP,
    /** Treats taken out by the cat's human. */
    WITHDRAWAL,
    DEBIT,
    CREDIT
}
