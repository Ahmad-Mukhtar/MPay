package com.meowpay.dto.response;

import java.time.Instant;
import java.util.UUID;

public record TopUpResponse(UUID id, long catId, long amount, Instant createdAt) {
}
