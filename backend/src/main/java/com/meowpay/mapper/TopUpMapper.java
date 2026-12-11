package com.meowpay.mapper;

import com.meowpay.dto.request.TopUpRequest;
import com.meowpay.dto.response.TopUpResponse;
import com.meowpay.entity.TopUp;
import com.meowpay.service.model.TopUpCommand;

public final class TopUpMapper {

    private TopUpMapper() {
    }

    public static TopUpCommand toCommand(long catId, TopUpRequest request) {
        return new TopUpCommand(catId, request.amount());
    }

    public static TopUpResponse toResponse(TopUp topUp) {
        return new TopUpResponse(topUp.getId(), topUp.getCatId(), topUp.getAmount(), topUp.getCreatedAt());
    }
}
