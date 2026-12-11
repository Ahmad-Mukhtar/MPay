package com.meowpay.service.model;

import com.meowpay.dto.response.WithdrawalResponse;
import com.meowpay.entity.TransferStatus;

/** Result of a withdrawal; {@code replayed} means an earlier request with the same key decided it. */
public record WithdrawalOutcome(WithdrawalResponse withdrawal, boolean replayed) {

    public boolean declined() {
        return withdrawal.status() == TransferStatus.DECLINED;
    }
}
