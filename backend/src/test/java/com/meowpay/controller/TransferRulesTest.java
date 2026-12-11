package com.meowpay.controller;

import com.meowpay.service.model.IdempotencyKey;
import com.meowpay.support.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Business rules and input validation of POST /api/transfers, against real Postgres. */
class TransferRulesTest extends IntegrationTest {

    private static final long UNKNOWN_CAT_ID = 999_999L;

    private long whiskers;
    private long shadow;

    @BeforeEach
    void setUp() {
        whiskers = catIdByName("Whiskers"); // seeded with 500
        shadow = catIdByName("Shadow");     // seeded with 50
    }

    @Test
    void completedTransferMovesTreatsAndWritesBalancedLedgerEntries() throws Exception {
        postTransfer(newKey(), whiskers, shadow, 120)
                .andExpect(status().isCreated())
                .andExpect(header().doesNotExist(TransferController.REPLAYED_HEADER))
                .andExpect(jsonPath("$.id", notNullValue()))
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.amount").value(120))
                .andExpect(jsonPath("$.failureCode").doesNotExist());

        assertThat(balanceOf(whiskers)).isEqualTo(380);
        assertThat(balanceOf(shadow)).isEqualTo(170);
        assertThat(jdbc.queryForList(
                "SELECT amount FROM ledger_entries WHERE transfer_id IS NOT NULL ORDER BY amount", Long.class))
                .containsExactly(-120L, 120L);
    }

    @Test
    void senderCanSpendExactlyTheirWholeBalance() throws Exception {
        postTransfer(newKey(), shadow, whiskers, 50).andExpect(status().isCreated());

        assertThat(balanceOf(shadow)).isZero();
    }

    @Test
    void insufficientFundsIsDeclinedRecordedAndMovesNothing() throws Exception {
        postTransfer(newKey(), shadow, whiskers, 51)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_FUNDS"))
                .andExpect(jsonPath("$.transferId", notNullValue()));

        assertThat(balanceOf(shadow)).isEqualTo(50);
        assertThat(balanceOf(whiskers)).isEqualTo(500);
        assertThat(jdbc.queryForObject("SELECT status FROM transfers", String.class)).isEqualTo("DECLINED");
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM ledger_entries WHERE transfer_id IS NOT NULL", Long.class)).isZero();
    }

    @Test
    void selfTransferIsRejected() throws Exception {
        postTransfer(newKey(), whiskers, whiskers, 10)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("SELF_TRANSFER"));

        assertThat(countRows("transfers")).isZero();
    }

    @Test
    void unknownSenderIsNotFound() throws Exception {
        postTransfer(newKey(), UNKNOWN_CAT_ID, whiskers, 10)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CAT_NOT_FOUND"));
    }

    @Test
    void unknownRecipientIsNotFoundAndSenderKeepsTreats() throws Exception {
        postTransfer(newKey(), whiskers, UNKNOWN_CAT_ID, 10)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CAT_NOT_FOUND"));

        assertThat(balanceOf(whiskers)).isEqualTo(500);
        assertThat(countRows("transfers")).isZero();
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -5})
    void nonPositiveAmountFailsValidation(long amount) throws Exception {
        postTransfer(newKey(), whiskers, shadow, amount)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value("amount"));
    }

    @Test
    void missingFieldFailsValidation() throws Exception {
        postTransferJson(newKey(), "{\"fromCatId\":%d,\"toCatId\":%d}".formatted(whiskers, shadow))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value("amount"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"1.5", "\"100\"", "\"lots\""})
    void nonIntegerAmountIsRejectedNotTruncated(String amountJson) throws Exception {
        postTransferJson(newKey(), "{\"fromCatId\":%d,\"toCatId\":%d,\"amount\":%s}"
                .formatted(whiskers, shadow, amountJson))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));

        assertThat(countRows("transfers")).isZero();
    }

    @Test
    void missingIdempotencyKeyIsRejected() throws Exception {
        postTransfer(null, whiskers, shadow, 10)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_IDEMPOTENCY_KEY"));
    }

    @Test
    void overlongIdempotencyKeyIsRejected() throws Exception {
        postTransfer("k".repeat(IdempotencyKey.MAX_LENGTH + 1), whiskers, shadow, 10)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_IDEMPOTENCY_KEY"));
    }

    private static String newKey() {
        return UUID.randomUUID().toString();
    }
}
