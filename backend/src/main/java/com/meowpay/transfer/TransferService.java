package com.meowpay.transfer;

import com.meowpay.cat.CatService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class TransferService {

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
     * method can recover after that transaction has rolled back.
     */
    public TransferOutcome transfer(IdempotencyKey key, TransferCommand command) {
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
}
