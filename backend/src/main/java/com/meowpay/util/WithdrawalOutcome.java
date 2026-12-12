package com.meowpay.util;

import com.meowpay.dto.response.WithdrawalResponse;
import com.meowpay.entity.TransferStatus;

public record WithdrawalOutcome(WithdrawalResponse withdrawal, boolean replayed) {

    public boolean declined() {
        return withdrawal.status() == TransferStatus.DECLINED;
    }
}
