package com.meowpay.service;

import com.meowpay.dto.response.TopUpResponse;
import com.meowpay.exception.MeowPayException;
import com.meowpay.service.model.IdempotencyKey;
import com.meowpay.service.model.TopUpCommand;
import com.meowpay.service.model.TopUpOutcome;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class TopUpService {

    private static final Logger log = LoggerFactory.getLogger(TopUpService.class);

    private final TopUpProcessor processor;

    public TopUpService(TopUpProcessor processor) {
        this.processor = processor;
    }

    /** Not transactional, for the same reasons as {@link TransferService#transfer}. */
    public TopUpOutcome topUp(IdempotencyKey key, TopUpCommand command) {
        try {
            TopUpOutcome outcome = IdempotencyRaceRecovery.run(
                    () -> processor.process(key, command),
                    () -> processor.findPrevious(key, command));
            TopUpResponse topUp = outcome.topUp();
            log.atInfo()
                    .addKeyValue("topUpId", topUp.id())
                    .addKeyValue("catId", topUp.catId())
                    .addKeyValue("amount", topUp.amount())
                    .addKeyValue("replayed", outcome.replayed())
                    .log("Top-up completed");
            return outcome;
        } catch (MeowPayException e) {
            log.atInfo()
                    .addKeyValue("catId", command.catId())
                    .addKeyValue("amount", command.amount())
                    .addKeyValue("code", e.getCode())
                    .log("Top-up rejected");
            throw e;
        }
    }
}
