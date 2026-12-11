package com.meowpay.mapper;

import com.meowpay.dto.request.WithdrawalRequest;
import com.meowpay.dto.response.WithdrawalResponse;
import com.meowpay.entity.Withdrawal;
import com.meowpay.service.model.WithdrawalCommand;

public final class WithdrawalMapper {

    private WithdrawalMapper() {
    }

    public static WithdrawalCommand toCommand(long catId, WithdrawalRequest request) {
        return new WithdrawalCommand(catId, request.amount());
    }

    public static WithdrawalResponse toResponse(Withdrawal withdrawal) {
        return new WithdrawalResponse(withdrawal.getId(), withdrawal.getCatId(), withdrawal.getAmount(),
                withdrawal.getStatus(), withdrawal.getFailureCode(), withdrawal.getCreatedAt());
    }
}
