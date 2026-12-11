package com.meowpay.service;

import org.springframework.dao.DataIntegrityViolationException;

import java.util.Optional;
import java.util.function.Supplier;

/**
 * Two requests with the same new idempotency key can both miss the "seen this key?" lookup. The
 * UNIQUE constraint on the key lets only one insert win; the loser's whole transaction (balance
 * changes included) rolls back. This helper then answers the loser with the winner's stored
 * outcome, exactly as a later retry would get it. If nothing holds the key, the violation was
 * something else and is rethrown.
 */
final class IdempotencyRaceRecovery {

    private IdempotencyRaceRecovery() {
    }

    /**
     * @param attempt  the transactional operation; must run in its own transaction
     * @param previous looks up the stored outcome for the same key, in a new transaction
     */
    static <T> T run(Supplier<T> attempt, Supplier<Optional<T>> previous) {
        try {
            return attempt.get();
        } catch (DataIntegrityViolationException e) {
            return previous.get().orElseThrow(() -> e);
        }
    }
}
