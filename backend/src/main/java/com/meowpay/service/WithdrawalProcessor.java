package com.meowpay.service;

import com.meowpay.entity.Cat;
import com.meowpay.entity.TransferStatus;
import com.meowpay.entity.Withdrawal;
import com.meowpay.exception.ErrorCode;
import com.meowpay.exception.MeowPayException;
import com.meowpay.mapper.WithdrawalMapper;
import com.meowpay.repository.CatRepository;
import com.meowpay.repository.WithdrawalRepository;
import com.meowpay.util.IdempotencyKey;
import com.meowpay.util.WithdrawalCommand;
import com.meowpay.util.WithdrawalOutcome;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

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
            withdrawal = Withdrawal.declined(key.value(), hash, command.catId(), command.amount(),
                    ErrorCode.INSUFFICIENT_FUNDS, now);
        }

        withdrawalRepository.saveAndFlush(withdrawal);
        if (withdrawal.getStatus() == TransferStatus.COMPLETED) {
            ledgerService.recordWithdrawal(withdrawal.getId(), command.catId(), command.amount(), now);
        }
        return new WithdrawalOutcome(WithdrawalMapper.toResponse(withdrawal), false);
    }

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
