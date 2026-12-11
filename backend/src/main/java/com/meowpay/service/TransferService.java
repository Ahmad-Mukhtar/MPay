package com.meowpay.service;

import com.meowpay.dto.response.TransferHistoryItem;
import com.meowpay.dto.response.TransferResponse;
import com.meowpay.exception.MeowPayException;
import com.meowpay.repository.TransferRepository;
import com.meowpay.service.model.IdempotencyKey;
import com.meowpay.service.model.TransferCommand;
import com.meowpay.service.model.TransferOutcome;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class TransferService {

    private static final Logger log = LoggerFactory.getLogger(TransferService.class);

    private final TransferProcessor processor;
    private final TransferRepository transferRepository;
    private final CatService catService;

    public TransferService(TransferProcessor processor, TransferRepository transferRepository,
                           CatService catService) {
        this.processor = processor;
        this.transferRepository = transferRepository;
        this.catService = catService;
    }

    /**
     * Deliberately not transactional: the transaction lives in {@link TransferProcessor}, so this
     * method can recover after that transaction has rolled back, and it only logs outcomes that
     * have actually been committed.
     */
    public TransferOutcome transfer(IdempotencyKey key, TransferCommand command) {
        try {
            TransferOutcome outcome = processWithRaceRecovery(key, command);
            logOutcome(outcome);
            return outcome;
        } catch (MeowPayException e) {
            log.atInfo()
                    .addKeyValue("fromCatId", command.fromCatId())
                    .addKeyValue("toCatId", command.toCatId())
                    .addKeyValue("amount", command.amount())
                    .addKeyValue("code", e.getCode())
                    .log("Transfer rejected");
            throw e;
        }
    }

    private TransferOutcome processWithRaceRecovery(IdempotencyKey key, TransferCommand command) {
        try {
            return processor.process(key, command);
        } catch (DataIntegrityViolationException e) {
            // Two requests with the same new key can both miss the lookup at the start of
            // process(). The UNIQUE constraint on idempotency_key lets only one insert win; the
            // loser's whole transaction (balances included) rolls back and lands here. We then
            // answer the loser with the winner's outcome, exactly as a later retry would get it.
            // If no transfer holds this key, the violation was something else: rethrow.
            return processor.findPrevious(key, command).orElseThrow(() -> e);
        }
    }

    @Transactional(readOnly = true)
    public List<TransferHistoryItem> history(long catId, int limit) {
        catService.requireExists(catId);
        return transferRepository.findHistory(catId, Limit.of(limit));
    }

    /** Ids and amounts only: enough to trace a transfer, nothing a log reader should not see. */
    private static void logOutcome(TransferOutcome outcome) {
        TransferResponse transfer = outcome.transfer();
        log.atInfo()
                .addKeyValue("transferId", transfer.id())
                .addKeyValue("fromCatId", transfer.fromCatId())
                .addKeyValue("toCatId", transfer.toCatId())
                .addKeyValue("amount", transfer.amount())
                .addKeyValue("status", transfer.status())
                .addKeyValue("replayed", outcome.replayed())
                .log("Transfer {}", transfer.status());
    }
}
