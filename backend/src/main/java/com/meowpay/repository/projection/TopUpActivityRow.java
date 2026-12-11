package com.meowpay.repository.projection;

import java.time.Instant;
import java.util.UUID;

/** A top-up joined with its cat's name, read for the activity feed. */
public record TopUpActivityRow(UUID id, long catId, String catName, long amount, Instant createdAt) {
}
