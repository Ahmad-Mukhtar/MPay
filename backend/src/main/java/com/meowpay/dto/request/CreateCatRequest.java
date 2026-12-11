package com.meowpay.dto.request;

import com.meowpay.service.model.CatName;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request body for POST /api/cats. A new cat always starts with 0 treats. These are only cheap
 * first-pass checks on the raw input; the rules that matter run on the normalized name in
 * {@link com.meowpay.service.model.CatName}.
 */
public record CreateCatRequest(
        @NotBlank @Size(max = CatName.MAX_LENGTH) String name) {
}
