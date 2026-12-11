package com.meowpay.service;

import com.meowpay.entity.Cat;
import com.meowpay.entity.TransferStatus;
import com.meowpay.entity.Withdrawal;
import com.meowpay.exception.ErrorCode;
import com.meowpay.exception.MeowPayException;
import com.meowpay.mapper.WithdrawalMapper;
import com.meowpay.repository.CatRepository;
import com.meowpay.repository.WithdrawalRepository;
import com.meowpay.service.model.IdempotencyKey;
import com.meowpay.service.model.WithdrawalCommand;
import com.meowpay.service.model.WithdrawalOutcome;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

/**
 * The withdrawal transaction: lock the cat, check and debit its balance, record the withdrawal
 * and its ledger entry, all or nothing. Only {@link WithdrawalService} should call it.
 */
@Component
public class WithdrawalProcessor {

    private final CatRepository catRepository;
    private final WithdrawalRepository withdrawalRepository;
    private final LedgerService ledgerService;
    private final Clock clock;

    public WithdrawalProcessor(CatRepository catRepository, WithdrawalRepository withdrawalRepository,
                               LedgerService ledgerService, Clock clock) {
        this.catRepository = catRepository;
        this.withdrawalRepository = withdrawalRepository;
        this.ledgerService = ledgerService;
        this.clock = clock;
    }

    @Transactional
    public WithdrawalOutcome process(IdempotencyKey key, WithdrawalCommand command) {
        Optional<WithdrawalOutcome> previous = findPrevious(key, command);
        if (previous.isPresent()) {
            return previous.get();
        }

        // Same row lock as transfers, top-ups and deletes: the balance check and the debit cannot
        // interleave with any other change to this cat's treats.
        Cat cat = catRepository.findByIdForUpdate(command.catId())
                .filter(found -> !found.isDeleted())
                .orElseThrow(() -> new MeowPayException(ErrorCode.CAT_NOT_FOUND,
                        "Cat " + command.catId() + " does not exist"));
        Instant now = Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
        String hash = command.requestHash();

        Withdrawal withdrawal;
        if (cat.canAfford(command.amount())) {
            cat.debit(command.amount());
            withdrawal = Withdrawal.completed(key.value(), hash, command.catId(), command.amount(), now);
        } else {
            // Recorded like a declined transfer, so a retry with this key never succeeds later.
            withdrawal = Withdrawal.declined(key.value(), hash, command.catId(), command.amount(),
                    ErrorCode.INSUFFICIENT_FUNDS, now);
        }

        // Flush now so a duplicate idempotency key fails here, before the ledger write.
        withdrawalRepository.saveAndFlush(withdrawal);
        if (withdrawal.getStatus() == TransferStatus.COMPLETED) {
            ledgerService.recordWithdrawal(withdrawal.getId(), command.catId(), command.amount(), now);
        }
        return new WithdrawalOutcome(WithdrawalMapper.toResponse(withdrawal), false);
    }

    /** Same rules as transfers: same payload replays, a different payload is a conflict. */
    @Transactional(readOnly = true)
    public Optional<WithdrawalOutcome> findPrevious(IdempotencyKey key, WithdrawalCommand command) {
        return withdrawalRepository.findByIdempotencyKey(key.value()).map(existing -> {
            if (!existing.getRequestHash().equals(command.requestHash())) {
                throw new MeowPayException(ErrorCode.IDEMPOTENCY_CONFLICT,
                        "Idempotency-Key was already used for a different withdrawal");
            }
            return new WithdrawalOutcome(WithdrawalMapper.toResponse(existing), true);
        });
    }
}
