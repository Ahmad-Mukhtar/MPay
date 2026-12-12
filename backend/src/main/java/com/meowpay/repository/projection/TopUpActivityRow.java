package com.meowpay.repository.projection;

import java.time.Instant;
import java.util.UUID;

public record TopUpActivityRow(UUID id, long catId, String catName, long amount, Instant createdAt) {
}
