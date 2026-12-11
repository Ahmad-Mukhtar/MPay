package com.meowpay.transfer;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

/**
 * Entry point for transfers. Deliberately not transactional itself: it wraps the transaction in
 * {@link TransferProcessor} so it can recover after that transaction has rolled back.
 */
@Service
public class TransferService {

    private final TransferProcessor processor;

    public TransferService(TransferProcessor processor) {
        this.processor = processor;
    }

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
}
