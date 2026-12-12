package com.meowpay.service;

import org.springframework.dao.DataIntegrityViolationException;

import java.util.Optional;
import java.util.function.Supplier;

final class IdempotencyRaceRecovery {

    private IdempotencyRaceRecovery() {
    }


    static <T> T run(Supplier<T> attempt, Supplier<Optional<T>> previous) {
        try {
            return attempt.get();
        } catch (DataIntegrityViolationException e) {
            return previous.get().orElseThrow(() -> e);
        }
    }
}
