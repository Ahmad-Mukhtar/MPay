package com.meowpay.service;

import com.meowpay.entity.Cat;
import com.meowpay.entity.Transfer;
import com.meowpay.entity.TransferStatus;
import com.meowpay.exception.ErrorCode;
import com.meowpay.exception.MeowPayException;
import com.meowpay.mapper.TransferMapper;
import com.meowpay.repository.CatRepository;
import com.meowpay.repository.TransferRepository;
import com.meowpay.service.model.IdempotencyKey;
import com.meowpay.service.model.TransferCommand;
import com.meowpay.service.model.TransferOutcome;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

/**
 * The money-moving transaction. Everything in {@link #process} commits or rolls back together:
 * the balance updates, the transfer record and its ledger entries. Only {@link TransferService}
 * should call it.
 */
@Component
public class TransferProcessor {

    private final CatRepository catRepository;
    private final TransferRepository transferRepository;
    private final LedgerService ledgerService;
    private final Clock clock;

    public TransferProcessor(CatRepository catRepository, TransferRepository transferRepository,
                             LedgerService ledgerService, Clock clock) {
        this.catRepository = catRepository;
        this.transferRepository = transferRepository;
        this.ledgerService = ledgerService;
        this.clock = clock;
    }

    @Transactional
    public TransferOutcome process(IdempotencyKey key, TransferCommand command) {
        Optional<TransferOutcome> previous = findPrevious(key, command);
        if (previous.isPresent()) {
            return previous.get();
        }
        if (command.fromCatId() == command.toCatId()) {
            throw new MeowPayException(ErrorCode.SELF_TRANSFER, "Sender and recipient must be different cats");
        }

        Parties parties = lockParties(command.fromCatId(), command.toCatId());
        // The database stores microseconds; truncating keeps a replayed response byte-identical.
        Instant now = Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
        String hash = command.requestHash();

        // The balance check happens while we hold the sender's row lock, so no concurrent
        // transfer can spend the same treats between this check and the debit.
        Transfer transfer;
        if (parties.sender().canAfford(command.amount())) {
            parties.sender().debit(command.amount());
            parties.recipient().credit(command.amount());
            transfer = Transfer.completed(key.value(), hash, command.fromCatId(), command.toCatId(),
                    command.amount(), now);
        } else {
            // A decline is a business outcome, not an error: we commit it so a retry with the
            // same key gets the same answer instead of silently succeeding later.
            transfer = Transfer.declined(key.value(), hash, command.fromCatId(), command.toCatId(),
                    command.amount(), ErrorCode.INSUFFICIENT_FUNDS, now);
        }

        // Flush now so a duplicate idempotency key fails here, before any ledger work.
        transferRepository.saveAndFlush(transfer);
        if (transfer.getStatus() == TransferStatus.COMPLETED) {
            ledgerService.recordTransfer(transfer.getId(), command.fromCatId(), command.toCatId(),
                    command.amount(), now);
        }
        return new TransferOutcome(TransferMapper.toResponse(transfer), false);
    }

    /**
     * Looks up an earlier request with this key. Same payload: return its stored outcome
     * unchanged (no money moves again). Different payload: the client reused a key for a
     * different transfer, so we refuse instead of guessing which one it meant.
     */
    @Transactional(readOnly = true)
    public Optional<TransferOutcome> findPrevious(IdempotencyKey key, TransferCommand command) {
        return transferRepository.findByIdempotencyKey(key.value()).map(existing -> {
            if (!existing.getRequestHash().equals(command.requestHash())) {
                throw new MeowPayException(ErrorCode.IDEMPOTENCY_CONFLICT,
                        "Idempotency-Key was already used for a different transfer");
            }
            return new TransferOutcome(TransferMapper.toResponse(existing), true);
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
                .filter(cat -> !cat.isDeleted())
                .orElseThrow(() -> new MeowPayException(ErrorCode.CAT_NOT_FOUND, "Cat " + catId + " does not exist"));
    }

    private record Parties(Cat sender, Cat recipient) {
    }
}
