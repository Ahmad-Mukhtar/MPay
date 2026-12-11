package com.meowpay.ledger;

public enum EntryType {
    /** Seeded starting balance; stands in for a top-up, which is out of scope. */
    OPENING,
    DEBIT,
    CREDIT
}
