package com.meowpay.service;

import com.meowpay.entity.Cat;
import com.meowpay.entity.Transfer;
import com.meowpay.entity.TransferStatus;
import com.meowpay.exception.ErrorCode;
import com.meowpay.exception.MeowPayException;
import com.meowpay.mapper.TransferMapper;
import com.meowpay.repository.CatRepository;
import com.meowpay.repository.TransferRepository;
import com.meowpay.util.IdempotencyKey;
import com.meowpay.util.TransferCommand;
import com.meowpay.util.TransferOutcome;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;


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
        Instant now = Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
        String hash = command.requestHash();


        Transfer transfer;
        if (parties.sender().canAfford(command.amount())) {
            parties.sender().debit(command.amount());
            parties.recipient().credit(command.amount());
            transfer = Transfer.completed(key.value(), hash, command.fromCatId(), command.toCatId(),
                    command.amount(), now);
        } else {
            transfer = Transfer.declined(key.value(), hash, command.fromCatId(), command.toCatId(),
                    command.amount(), ErrorCode.INSUFFICIENT_FUNDS, now);
        }

        transferRepository.saveAndFlush(transfer);
        if (transfer.getStatus() == TransferStatus.COMPLETED) {
            ledgerService.recordTransfer(transfer.getId(), command.fromCatId(), command.toCatId(),
                    command.amount(), now);
        }
        return new TransferOutcome(TransferMapper.toResponse(transfer), false);
    }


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
