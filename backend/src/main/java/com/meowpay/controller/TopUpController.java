package com.meowpay.controller;

import com.meowpay.dto.request.TopUpRequest;
import com.meowpay.dto.response.TopUpResponse;
import com.meowpay.mapper.TopUpMapper;
import com.meowpay.service.TopUpService;
import com.meowpay.service.model.IdempotencyKey;
import com.meowpay.service.model.TopUpOutcome;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/cats/{catId}/top-ups")
public class TopUpController {

    private final TopUpService topUpService;

    public TopUpController(TopUpService topUpService) {
        this.topUpService = topUpService;
    }

    /** 201 with the top-up; a retry with the same key returns it again with {@code Idempotent-Replayed: true}. */
    @PostMapping
    public ResponseEntity<TopUpResponse> topUp(
            @PathVariable long catId,
            @IdempotencyKeyHeader @RequestHeader(name = ApiHeaders.IDEMPOTENCY_KEY, required = false)
            String idempotencyKey,
            @Valid @RequestBody TopUpRequest request) {
        TopUpOutcome outcome = topUpService.topUp(
                IdempotencyKey.of(idempotencyKey), TopUpMapper.toCommand(catId, request));

        ResponseEntity.BodyBuilder response = ResponseEntity.status(HttpStatus.CREATED);
        if (outcome.replayed()) {
            response.header(ApiHeaders.IDEMPOTENT_REPLAYED, Boolean.TRUE.toString());
        }
        return response.body(outcome.topUp());
    }
}
