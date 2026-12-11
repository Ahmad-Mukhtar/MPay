package com.meowpay.controller;

import com.meowpay.dto.request.TransferRequest;
import com.meowpay.dto.response.TransferResponse;
import com.meowpay.exception.Problems;
import com.meowpay.mapper.TransferMapper;
import com.meowpay.service.TransferService;
import com.meowpay.service.model.IdempotencyKey;
import com.meowpay.service.model.TransferOutcome;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class TransferController {

    private final TransferService transferService;

    public TransferController(TransferService transferService) {
        this.transferService = transferService;
    }

    /**
     * 201 with the transfer when treats moved; 422 INSUFFICIENT_FUNDS when the transfer was
     * declined (and recorded). A retry with the same key gets the same status and body back,
     * plus {@code Idempotent-Replayed: true}.
     */
    @PostMapping("/transfers")
    public ResponseEntity<Object> createTransfer(
            @IdempotencyKeyHeader @RequestHeader(name = ApiHeaders.IDEMPOTENCY_KEY, required = false)
            String idempotencyKey,
            @Valid @RequestBody TransferRequest request) {
        TransferOutcome outcome = transferService.transfer(
                IdempotencyKey.of(idempotencyKey), TransferMapper.toCommand(request));

        HttpStatus status = outcome.declined() ? HttpStatus.UNPROCESSABLE_ENTITY : HttpStatus.CREATED;
        ResponseEntity.BodyBuilder response = ResponseEntity.status(status);
        if (outcome.replayed()) {
            response.header(ApiHeaders.IDEMPOTENT_REPLAYED, Boolean.TRUE.toString());
        }
        return response.body(outcome.declined() ? declinedProblem(outcome.transfer()) : outcome.transfer());
    }

    private static ProblemDetail declinedProblem(TransferResponse transfer) {
        ProblemDetail problem = Problems.of(transfer.failureCode(),
                "Not enough treats to send " + transfer.amount());
        // The decline is a stored record; its id lets support find it in the activity feed.
        problem.setProperty("transferId", transfer.id());
        return problem;
    }
}
