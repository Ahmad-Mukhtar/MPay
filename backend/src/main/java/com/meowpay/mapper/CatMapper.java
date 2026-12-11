package com.meowpay.mapper;

import com.meowpay.dto.response.CatResponse;
import com.meowpay.entity.Cat;

/** Entity → DTO mapping, so entities never leave the service layer. */
public final class CatMapper {

    private CatMapper() {
    }

    public static CatResponse toResponse(Cat cat) {
        return new CatResponse(cat.getId(), cat.getName(), cat.getBalance());
    }
}
