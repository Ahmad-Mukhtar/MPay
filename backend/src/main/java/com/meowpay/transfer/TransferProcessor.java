package com.meowpay.transfer;

import com.meowpay.cat.Cat;
import com.meowpay.cat.CatRepository;
import com.meowpay.common.error.ErrorCode;
import com.meowpay.common.error.MeowPayException;
import com.meowpay.ledger.LedgerService;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

/**
 * The money-moving transaction. Everything in {@link #process} commits or rolls back together:
 * the balance updates, the transfer record and its ledger entries.
 */
@Component
class TransferProcessor {

    private final CatRepository catRepository;
    private final TransferRepository transferRepository;
    private final LedgerService ledgerService;
    private final Clock clock;

    TransferProcessor(CatRepository catRepository, TransferRepository transferRepository,
                      LedgerService ledgerService, Clock clock) {
        this.catRepository = catRepository;
        this.transferRepository = transferRepository;
        this.ledgerService = ledgerService;
        this.clock = clock;
    }

    @Transactional
    TransferOutcome process(IdempotencyKey key, TransferCommand command) {
        Optional<TransferOutcome> previous = findPrevious(key, command);
        if (previous.isPresent()) {
            return previous.get();
        }
        if (command.fromCatId() == command.toCatId()) {
            throw new MeowPayException(ErrorCode.SELF_TRANSFER, "Sender and recipient must be different cats");
        }

        Parties parties = lockParties(command.fromCatId(), command.toCatId());
        // Postgres stores microseconds; truncating keeps a replayed response byte-identical.
        Instant now = Instant.now(clock).truncatedTo(ChronoUnit.MICROS);

        // The balance check happens while we hold the sender's row lock, so no concurrent
        // transfer can spend the same treats between this check and the debit.
        Transfer transfer;
        if (parties.sender().canAfford(command.amount())) {
            parties.sender().debit(command.amount());
            parties.recipient().credit(command.amount());
            transfer = Transfer.completed(key, command, now);
        } else {
            // A decline is a business outcome, not an error: we commit it so a retry with the
            // same key gets the same answer instead of silently succeeding later.
            transfer = Transfer.declined(key, command, ErrorCode.INSUFFICIENT_FUNDS, now);
        }

        // Flush now so a duplicate idempotency key fails here, before any ledger work.
        transferRepository.saveAndFlush(transfer);
        if (transfer.getStatus() == TransferStatus.COMPLETED) {
            ledgerService.recordTransfer(transfer.getId(), command.fromCatId(), command.toCatId(),
                    command.amount(), now);
        }
        return new TransferOutcome(TransferResponse.from(transfer), false);
    }

    /**
     * Looks up an earlier request with this key. Same payload: return its stored outcome
     * unchanged (no money moves again). Different payload: the client reused a key for a
     * different transfer, so we refuse instead of guessing which one it meant.
     */
    @Transactional(readOnly = true)
    Optional<TransferOutcome> findPrevious(IdempotencyKey key, TransferCommand command) {
        return transferRepository.findByIdempotencyKey(key.value()).map(existing -> {
            if (!existing.getRequestHash().equals(command.requestHash())) {
                throw new MeowPayException(ErrorCode.IDEMPOTENCY_CONFLICT,
                        "Idempotency-Key was already used for a different transfer");
            }
            return new TransferOutcome(TransferResponse.from(existing), true);
        });
    }

    /**
     * Locks both cats in ascending id order, whichever is the sender. If A→B and B→A run at the
     * same time, both try to lock min(A, B) first, so one waits for the other instead of each
     * holding one lock and waiting for the other's (a deadlock).
     */
    private Parties lockParties(long fromCatId, long toCatId) {
        Cat first = lockCat(Math.min(fromCatId, toCatId));
        Cat second = lockCat(Math.max(fromCatId, toCatId));
        return first.getId() == fromCatId ? new Parties(first, second) : new Parties(second, first);
    }

    private Cat lockCat(long catId) {
        return catRepository.findByIdForUpdate(catId)
                .orElseThrow(() -> new MeowPayException(ErrorCode.CAT_NOT_FOUND, "Cat " + catId + " does not exist"));
    }

    private record Parties(Cat sender, Cat recipient) {
    }
}
