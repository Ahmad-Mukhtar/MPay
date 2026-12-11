package com.meowpay.controller;

import com.meowpay.dto.request.TransferRequest;
import com.meowpay.dto.response.TransferHistoryItem;
import com.meowpay.dto.response.TransferResponse;
import com.meowpay.exception.Problems;
import com.meowpay.mapper.TransferMapper;
import com.meowpay.service.TransferService;
import com.meowpay.service.model.IdempotencyKey;
import com.meowpay.service.model.TransferOutcome;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api")
public class TransferController {

    public static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";
    public static final String REPLAYED_HEADER = "Idempotent-Replayed";
    private static final String DEFAULT_HISTORY_LIMIT = "20";
    private static final int MAX_HISTORY_LIMIT = 100;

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
            @RequestHeader(name = IDEMPOTENCY_KEY_HEADER, required = false) String idempotencyKey,
            @Valid @RequestBody TransferRequest request) {
        TransferOutcome outcome = transferService.transfer(
                IdempotencyKey.of(idempotencyKey), TransferMapper.toCommand(request));

        HttpStatus status = outcome.declined() ? HttpStatus.UNPROCESSABLE_ENTITY : HttpStatus.CREATED;
        ResponseEntity.BodyBuilder response = ResponseEntity.status(status);
        if (outcome.replayed()) {
            response.header(REPLAYED_HEADER, Boolean.TRUE.toString());
        }
        return response.body(outcome.declined() ? declinedProblem(outcome.transfer()) : outcome.transfer());
    }

    @GetMapping("/cats/{catId}/transfers")
    public List<TransferHistoryItem> history(
            @PathVariable long catId,
            @RequestParam(defaultValue = DEFAULT_HISTORY_LIMIT) @Min(1) @Max(MAX_HISTORY_LIMIT) int limit) {
        return transferService.history(catId, limit);
    }

    private static ProblemDetail declinedProblem(TransferResponse transfer) {
        ProblemDetail problem = Problems.of(transfer.failureCode(),
                "Not enough treats to send " + transfer.amount());
        // The decline is a stored record; its id lets support find it in the history.
        problem.setProperty("transferId", transfer.id());
        return problem;
    }
}
