package com.meowpay.service;

import com.meowpay.entity.Cat;
import com.meowpay.entity.TopUp;
import com.meowpay.exception.ErrorCode;
import com.meowpay.exception.MeowPayException;
import com.meowpay.mapper.TopUpMapper;
import com.meowpay.repository.CatRepository;
import com.meowpay.repository.TopUpRepository;
import com.meowpay.util.IdempotencyKey;
import com.meowpay.util.TopUpCommand;
import com.meowpay.util.TopUpOutcome;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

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

        Cat cat = catRepository.findByIdForUpdate(command.catId())
                .filter(found -> !found.isDeleted())
                .orElseThrow(() -> new MeowPayException(ErrorCode.CAT_NOT_FOUND,
                        "Cat " + command.catId() + " does not exist"));
        Instant now = Instant.now(clock).truncatedTo(ChronoUnit.MICROS);

        cat.credit(command.amount());
        TopUp topUp = TopUp.of(key.value(), command.requestHash(), command.catId(), command.amount(), now);
        topUpRepository.saveAndFlush(topUp);
        ledgerService.recordTopUp(topUp.getId(), command.catId(), command.amount(), now);
        return new TopUpOutcome(TopUpMapper.toResponse(topUp), false);
    }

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
