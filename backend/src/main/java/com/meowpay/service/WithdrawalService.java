package com.meowpay.service;

import com.meowpay.dto.response.WithdrawalResponse;
import com.meowpay.exception.MeowPayException;
import com.meowpay.service.model.IdempotencyKey;
import com.meowpay.service.model.WithdrawalCommand;
import com.meowpay.service.model.WithdrawalOutcome;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class WithdrawalService {

    private static final Logger log = LoggerFactory.getLogger(WithdrawalService.class);

    private final WithdrawalProcessor processor;

    public WithdrawalService(WithdrawalProcessor processor) {
        this.processor = processor;
    }

    /** Not transactional, for the same reasons as {@link TransferService#transfer}. */
    public WithdrawalOutcome withdraw(IdempotencyKey key, WithdrawalCommand command) {
        try {
            WithdrawalOutcome outcome = IdempotencyRaceRecovery.run(
                    () -> processor.process(key, command),
                    () -> processor.findPrevious(key, command));
            WithdrawalResponse withdrawal = outcome.withdrawal();
            log.atInfo()
                    .addKeyValue("withdrawalId", withdrawal.id())
                    .addKeyValue("catId", withdrawal.catId())
                    .addKeyValue("amount", withdrawal.amount())
                    .addKeyValue("status", withdrawal.status())
                    .addKeyValue("replayed", outcome.replayed())
                    .log("Withdrawal {}", withdrawal.status());
            return outcome;
        } catch (MeowPayException e) {
            log.atInfo()
                    .addKeyValue("catId", command.catId())
                    .addKeyValue("amount", command.amount())
                    .addKeyValue("code", e.getCode())
                    .log("Withdrawal rejected");
            throw e;
        }
    }
}
