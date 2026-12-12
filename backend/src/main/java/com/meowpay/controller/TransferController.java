package com.meowpay.controller;

import com.meowpay.api.annotation.IdempotencyKeyHeader;
import com.meowpay.common.ApiHeaders;
import com.meowpay.dto.request.TransferRequest;
import com.meowpay.dto.response.TransferResponse;
import com.meowpay.exception.Problems;
import com.meowpay.mapper.TransferMapper;
import com.meowpay.service.TransferService;
import com.meowpay.util.IdempotencyKey;
import com.meowpay.util.TransferOutcome;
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
        return response.body(outcome.declined() ? declinedTransfer(outcome.transfer()) : outcome.transfer());
    }

    private static ProblemDetail declinedTransfer(TransferResponse transfer) {
        ProblemDetail problem = Problems.of(transfer.failureCode(),
                "Not enough treats to send " + transfer.amount());
        problem.setProperty("transferId", transfer.id());
        return problem;
    }
}
