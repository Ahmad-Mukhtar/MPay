package com.meowpay.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Request body for POST /api/cats. A new cat always starts with 0 treats. */
public record CreateCatRequest(
        @NotBlank @Size(max = CreateCatRequest.MAX_NAME_LENGTH) String name) {

    /** Matches cats.name VARCHAR(50). */
    public static final int MAX_NAME_LENGTH = 50;
}
