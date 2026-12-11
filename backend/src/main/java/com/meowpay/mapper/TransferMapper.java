package com.meowpay.mapper;

import com.meowpay.dto.request.TransferRequest;
import com.meowpay.dto.response.TransferResponse;
import com.meowpay.entity.Transfer;
import com.meowpay.service.model.TransferCommand;

public final class TransferMapper {

    private TransferMapper() {
    }

    public static TransferCommand toCommand(TransferRequest request) {
        return new TransferCommand(request.fromCatId(), request.toCatId(), request.amount());
    }

    public static TransferResponse toResponse(Transfer transfer) {
        return new TransferResponse(transfer.getId(), transfer.getFromCatId(), transfer.getToCatId(),
                transfer.getAmount(), transfer.getStatus(), transfer.getFailureCode(), transfer.getCreatedAt());
    }
}
