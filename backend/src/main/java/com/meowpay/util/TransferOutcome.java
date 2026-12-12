package com.meowpay.util;

import com.meowpay.dto.response.TransferResponse;
import com.meowpay.entity.TransferStatus;


public record TransferOutcome(TransferResponse transfer, boolean replayed) {

    public boolean declined() {
        return transfer.status() == TransferStatus.DECLINED;
    }
}
