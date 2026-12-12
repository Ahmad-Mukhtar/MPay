package com.meowpay.controller;

import com.meowpay.common.ApiHeaders;
import com.meowpay.support.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class WithdrawalTest extends IntegrationTest {

    private long shadow;
    private long luna;

    @BeforeEach
    void setUp() {
        shadow = catIdByName("Shadow"); // 50
        luna = catIdByName("Luna");     // 250
    }

    @Test
    void takesTreatsOutAndWritesOneNegativeLedgerEntry() throws Exception {
        postWithdrawal("out-1", shadow, "20")
                .andExpect(status().isCreated())
                .andExpect(header().doesNotExist(ApiHeaders.IDEMPOTENT_REPLAYED))
                .andExpect(jsonPath("$.id", notNullValue()))
                .andExpect(jsonPath("$.catId").value(shadow))
                .andExpect(jsonPath("$.amount").value(20))
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.failureCode").doesNotExist());

        assertThat(balanceOf(shadow)).isEqualTo(30);
        assertThat(jdbc.queryForObject(
                "SELECT amount FROM ledger_entries WHERE entry_type = 'WITHDRAWAL'", Long.class)).isEqualTo(-20);
        assertThat(jdbc.queryForObject(
                "SELECT SUM(amount) FROM ledger_entries WHERE cat_id = ?", Long.class, shadow)).isEqualTo(30);
    }

    @Test
    void canEmptyTheJarExactly() throws Exception {
        postWithdrawal("out-all", shadow, "50").andExpect(status().isCreated());

        assertThat(balanceOf(shadow)).isZero();
    }

    @Test
    void overdrawIsDeclinedRecordedAndReplayedTheSameWay() throws Exception {
        String original = postWithdrawal("out-too-much", shadow, "51")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_FUNDS"))
                .andExpect(jsonPath("$.withdrawalId", notNullValue()))
                .andReturn().getResponse().getContentAsString();

        // Even after the cat can afford it, the same key keeps its recorded answer.
        postTopUp("refill", shadow, "100").andExpect(status().isCreated());
        String replay = postWithdrawal("out-too-much", shadow, "51")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(header().string(ApiHeaders.IDEMPOTENT_REPLAYED, "true"))
                .andReturn().getResponse().getContentAsString();

        assertThat(replay).isEqualTo(original);
        assertThat(balanceOf(shadow)).isEqualTo(150);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM ledger_entries WHERE entry_type = 'WITHDRAWAL'", Long.class)).isZero();
    }

    @Test
    void retryWithSameKeyTakesTreatsOutOnce() throws Exception {
        String original = postWithdrawal("out-retry", luna, "40")
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        String replay = postWithdrawal("out-retry", luna, "40")
                .andExpect(status().isCreated())
                .andExpect(header().string(ApiHeaders.IDEMPOTENT_REPLAYED, "true"))
                .andReturn().getResponse().getContentAsString();

        assertThat(replay).isEqualTo(original);
        assertThat(balanceOf(luna)).isEqualTo(210);
    }

    @Test
    void reusingKeyForDifferentAmountOrCatIsConflict() throws Exception {
        postWithdrawal("out-reused", luna, "10").andExpect(status().isCreated());

        postWithdrawal("out-reused", luna, "11")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_CONFLICT"));
        postWithdrawal("out-reused", shadow, "10")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_CONFLICT"));
    }

    @Test
    void sameKeyForTopUpAndWithdrawalAreIndependent() throws Exception {
        postTopUp("shared-key", luna, "10").andExpect(status().isCreated());
        postWithdrawal("shared-key", luna, "10").andExpect(status().isCreated());

        assertThat(balanceOf(luna)).isEqualTo(250);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-5"})
    void rejectsNonPositiveAmount(String amount) throws Exception {
        postWithdrawal("out-bad-" + amount, shadow, amount)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void rejectsFractionalAmount() throws Exception {
        postWithdrawal("out-frac", shadow, "1.5")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
    }

    @Test
    void requiresIdempotencyKey() throws Exception {
        postWithdrawal(null, shadow, "5")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_IDEMPOTENCY_KEY"));
    }

    @Test
    void unknownOrRemovedCatIsNotFound() throws Exception {
        postWithdrawal("out-unknown", 999_999, "5")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CAT_NOT_FOUND"));

        long ghost = createCat("Ghost");
        mockMvc.perform(delete("/api/cats/{id}", ghost)).andExpect(status().isNoContent());
        postWithdrawal("out-ghost", ghost, "5")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CAT_NOT_FOUND"));
    }

    @Test
    void emptyingTheJarThenRemovingTheCatWorks() throws Exception {
        postWithdrawal("empty-shadow", shadow, "50").andExpect(status().isCreated());

        mockMvc.perform(delete("/api/cats/{id}", shadow)).andExpect(status().isNoContent());
    }

    @Test
    void showsInActivityWithTheCatAsGiver() throws Exception {
        postTopUp("act-in", shadow, "5").andExpect(status().isCreated());
        postWithdrawal("act-out", shadow, "7").andExpect(status().isCreated());
        postWithdrawal("act-declined", shadow, "1000").andExpect(status().isUnprocessableEntity());

        mockMvc.perform(get("/api/cats/{id}/activity", shadow))
                .andExpect(jsonPath("$[*].type", contains("WITHDRAWAL", "WITHDRAWAL", "TOP_UP")))
                .andExpect(jsonPath("$[*].status", contains("DECLINED", "COMPLETED", "COMPLETED")))
                .andExpect(jsonPath("$[0].failureCode").value("INSUFFICIENT_FUNDS"))
                .andExpect(jsonPath("$[1].fromCatName").value("Shadow"))
                .andExpect(jsonPath("$[1].toCatId").doesNotExist())
                .andExpect(jsonPath("$[1].toCatName").doesNotExist());
    }
}
