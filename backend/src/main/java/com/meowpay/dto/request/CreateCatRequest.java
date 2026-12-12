package com.meowpay.dto.request;

import com.meowpay.util.CatName;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateCatRequest(
        @NotBlank @Size(max = CatName.MAX_LENGTH) String name) {
}
