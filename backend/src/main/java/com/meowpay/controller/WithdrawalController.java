package com.meowpay.controller;

import com.meowpay.dto.request.WithdrawalRequest;
import com.meowpay.dto.response.WithdrawalResponse;
import com.meowpay.exception.Problems;
import com.meowpay.mapper.WithdrawalMapper;
import com.meowpay.service.WithdrawalService;
import com.meowpay.service.model.IdempotencyKey;
import com.meowpay.service.model.WithdrawalOutcome;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/cats/{catId}/withdrawals")
public class WithdrawalController {

    private final WithdrawalService withdrawalService;

    public WithdrawalController(WithdrawalService withdrawalService) {
        this.withdrawalService = withdrawalService;
    }

    /**
     * 201 with the withdrawal when treats were taken out; 422 INSUFFICIENT_FUNDS when it was
     * declined (and recorded). A retry with the same key gets the same status and body back,
     * plus {@code Idempotent-Replayed: true}.
     */
    @PostMapping
    public ResponseEntity<Object> withdraw(
            @PathVariable long catId,
            @IdempotencyKeyHeader @RequestHeader(name = ApiHeaders.IDEMPOTENCY_KEY, required = false)
            String idempotencyKey,
            @Valid @RequestBody WithdrawalRequest request) {
        WithdrawalOutcome outcome = withdrawalService.withdraw(
                IdempotencyKey.of(idempotencyKey), WithdrawalMapper.toCommand(catId, request));

        HttpStatus status = outcome.declined() ? HttpStatus.UNPROCESSABLE_ENTITY : HttpStatus.CREATED;
        ResponseEntity.BodyBuilder response = ResponseEntity.status(status);
        if (outcome.replayed()) {
            response.header(ApiHeaders.IDEMPOTENT_REPLAYED, Boolean.TRUE.toString());
        }
        return response.body(outcome.declined() ? declinedProblem(outcome.withdrawal()) : outcome.withdrawal());
    }

    private static ProblemDetail declinedProblem(WithdrawalResponse withdrawal) {
        ProblemDetail problem = Problems.of(withdrawal.failureCode(),
                "Not enough treats to take out " + withdrawal.amount());
        problem.setProperty("withdrawalId", withdrawal.id());
        return problem;
    }
}
