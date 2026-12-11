package com.meowpay.transfer;

public enum TransferStatus {
    /** Treats moved; a matching debit/credit pair exists in the ledger. */
    COMPLETED,
    /** Rejected by a business rule; no treats moved and no ledger entries exist. */
    DECLINED
}
