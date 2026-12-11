package com.meowpay.service.model;

import com.meowpay.dto.response.TopUpResponse;

/** Result of a top-up; {@code replayed} means an earlier request with the same key decided it. */
public record TopUpOutcome(TopUpResponse topUp, boolean replayed) {
}
