package com.meowpay.service;

import com.meowpay.entity.Cat;
import com.meowpay.entity.TopUp;
import com.meowpay.exception.ErrorCode;
import com.meowpay.exception.MeowPayException;
import com.meowpay.mapper.TopUpMapper;
import com.meowpay.repository.CatRepository;
import com.meowpay.repository.TopUpRepository;
import com.meowpay.service.model.IdempotencyKey;
import com.meowpay.service.model.TopUpCommand;
import com.meowpay.service.model.TopUpOutcome;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

/**
 * The top-up transaction: credit the cat, record the top-up and its ledger entry, all or
 * nothing. Only {@link TopUpService} should call it.
 */
@Component
public class TopUpProcessor {

    private final CatRepository catRepository;
    private final TopUpRepository topUpRepository;
    private final LedgerService ledgerService;
    private final Clock clock;

    public TopUpProcessor(CatRepository catRepository, TopUpRepository topUpRepository,
                          LedgerService ledgerService, Clock clock) {
        this.catRepository = catRepository;
        this.topUpRepository = topUpRepository;
        this.ledgerService = ledgerService;
        this.clock = clock;
    }

    @Transactional
    public TopUpOutcome process(IdempotencyKey key, TopUpCommand command) {
        Optional<TopUpOutcome> previous = findPrevious(key, command);
        if (previous.isPresent()) {
            return previous.get();
        }

        // Same row lock as transfers and deletes: the credit cannot interleave with a concurrent
        // debit (lost update) or land on a cat that is being deleted.
        Cat cat = catRepository.findByIdForUpdate(command.catId())
                .filter(found -> !found.isDeleted())
                .orElseThrow(() -> new MeowPayException(ErrorCode.CAT_NOT_FOUND,
                        "Cat " + command.catId() + " does not exist"));
        Instant now = Instant.now(clock).truncatedTo(ChronoUnit.MICROS);

        cat.credit(command.amount());
        TopUp topUp = TopUp.of(key.value(), command.requestHash(), command.catId(), command.amount(), now);
        // Flush now so a duplicate idempotency key fails here, before the ledger write.
        topUpRepository.saveAndFlush(topUp);
        ledgerService.recordTopUp(topUp.getId(), command.catId(), command.amount(), now);
        return new TopUpOutcome(TopUpMapper.toResponse(topUp), false);
    }

    /** Same rules as transfers: same payload replays, a different payload is a conflict. */
    @Transactional(readOnly = true)
    public Optional<TopUpOutcome> findPrevious(IdempotencyKey key, TopUpCommand command) {
        return topUpRepository.findByIdempotencyKey(key.value()).map(existing -> {
            if (!existing.getRequestHash().equals(command.requestHash())) {
                throw new MeowPayException(ErrorCode.IDEMPOTENCY_CONFLICT,
                        "Idempotency-Key was already used for a different top-up");
            }
            return new TopUpOutcome(TopUpMapper.toResponse(existing), true);
        });
    }
}
