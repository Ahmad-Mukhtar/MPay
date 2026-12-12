package com.meowpay.service;

import com.meowpay.dto.response.TransferResponse;
import com.meowpay.exception.MeowPayException;
import com.meowpay.util.IdempotencyKey;
import com.meowpay.util.TransferCommand;
import com.meowpay.util.TransferOutcome;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class TransferService {

    private static final Logger log = LoggerFactory.getLogger(TransferService.class);

    private final TransferProcessor processor;

    public TransferService(TransferProcessor processor) {
        this.processor = processor;
    }


    public TransferOutcome transfer(IdempotencyKey key, TransferCommand command) {
        try {
            TransferOutcome outcome = processWithRaceRecovery(key, command);
            logOutcome(outcome);
            return outcome;
        } catch (MeowPayException e) {
            log.atInfo()
                    .addKeyValue("fromCatId", command.fromCatId())
                    .addKeyValue("toCatId", command.toCatId())
                    .addKeyValue("amount", command.amount())
                    .addKeyValue("code", e.getCode())
                    .log("Transfer rejected");
            throw e;
        }
    }

    private TransferOutcome processWithRaceRecovery(IdempotencyKey key, TransferCommand command) {
        return IdempotencyRaceRecovery.run(
                () -> processor.process(key, command),
                () -> processor.findPrevious(key, command));
    }

    private static void logOutcome(TransferOutcome outcome) {
        TransferResponse transfer = outcome.transfer();
        log.atInfo()
                .addKeyValue("transferId", transfer.id())
                .addKeyValue("fromCatId", transfer.fromCatId())
                .addKeyValue("toCatId", transfer.toCatId())
                .addKeyValue("amount", transfer.amount())
                .addKeyValue("status", transfer.status())
                .addKeyValue("replayed", outcome.replayed())
                .log("Transfer {}", transfer.status());
    }
}
