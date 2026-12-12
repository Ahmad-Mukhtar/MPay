package com.meowpay.util;

import com.meowpay.dto.response.TopUpResponse;

public record TopUpOutcome(TopUpResponse topUp, boolean replayed) {
}
