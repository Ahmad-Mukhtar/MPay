package com.meowpay.controller;

import com.meowpay.common.ApiHeaders;
import com.meowpay.support.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TopUpTest extends IntegrationTest {

    private long shadow;
    private long luna;

    @BeforeEach
    void setUp() {
        shadow = catIdByName("Shadow"); // 50
        luna = catIdByName("Luna");     // 250
    }

    @Test
    void addsTreatsAndWritesOneLedgerEntry() throws Exception {
        postTopUp("top-1", shadow, "100")
                .andExpect(status().isCreated())
                .andExpect(header().doesNotExist(ApiHeaders.IDEMPOTENT_REPLAYED))
                .andExpect(jsonPath("$.id", notNullValue()))
                .andExpect(jsonPath("$.catId").value(shadow))
                .andExpect(jsonPath("$.amount").value(100));

        assertThat(balanceOf(shadow)).isEqualTo(150);
        assertThat(jdbc.queryForObject(
                "SELECT SUM(amount) FROM ledger_entries WHERE cat_id = ?", Long.class, shadow)).isEqualTo(150);
        assertThat(jdbc.queryForObject(
                "SELECT entry_type FROM ledger_entries WHERE top_up_id IS NOT NULL", String.class)).isEqualTo("TOP_UP");
    }

    @Test
    void retryWithSameKeyAddsTreatsOnce() throws Exception {
        String original = postTopUp("top-retry", shadow, "100")
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        String replay = postTopUp("top-retry", shadow, "100")
                .andExpect(status().isCreated())
                .andExpect(header().string(ApiHeaders.IDEMPOTENT_REPLAYED, "true"))
                .andReturn().getResponse().getContentAsString();

        assertThat(replay).isEqualTo(original);
        assertThat(balanceOf(shadow)).isEqualTo(150);
        assertThat(countRows("top_ups")).isEqualTo(1);
    }

    @Test
    void reusingKeyForDifferentAmountOrCatIsConflict() throws Exception {
        postTopUp("top-reused", shadow, "100").andExpect(status().isCreated());

        postTopUp("top-reused", shadow, "999")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_CONFLICT"));
        postTopUp("top-reused", luna, "100")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_CONFLICT"));

        assertThat(balanceOf(shadow)).isEqualTo(150);
        assertThat(balanceOf(luna)).isEqualTo(250);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "1000001"})
    void rejectsAmountOutOfRange(String amount) throws Exception {
        postTopUp("top-bad-" + amount, shadow, amount)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        assertThat(balanceOf(shadow)).isEqualTo(50);
    }

    @ParameterizedTest
    @ValueSource(strings = {"1.5", "\"100\""})
    void rejectsNonIntegerAmount(String amount) throws Exception {
        postTopUp("top-nonint", shadow, amount)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
    }

    @Test
    void requiresIdempotencyKey() throws Exception {
        postTopUp(null, shadow, "100")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_IDEMPOTENCY_KEY"));
    }

    @Test
    void unknownOrDeletedCatIsNotFound() throws Exception {
        postTopUp("top-unknown", 999_999, "100")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CAT_NOT_FOUND"));

        long ghost = createCat("Ghost");
        mockMvc.perform(delete("/api/cats/{id}", ghost)).andExpect(status().isNoContent());
        postTopUp("top-ghost", ghost, "100")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CAT_NOT_FOUND"));
    }

    @Test
    void newCatCanBeFundedThenSendTreatsThenBeDeletedOnceEmpty() throws Exception {
        long pumpkin = createCat("Pumpkin");

        postTopUp("pumpkin-funds", pumpkin, "100").andExpect(status().isCreated());
        postTransfer("pumpkin-sends", pumpkin, luna, 40).andExpect(status().isCreated());

        assertThat(balanceOf(pumpkin)).isEqualTo(60);
        assertThat(balanceOf(luna)).isEqualTo(290);
        mockMvc.perform(delete("/api/cats/{id}", pumpkin))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CAT_HAS_BALANCE"));

        postTransfer("pumpkin-empties", pumpkin, luna, 60).andExpect(status().isCreated());
        mockMvc.perform(delete("/api/cats/{id}", pumpkin)).andExpect(status().isNoContent());
        assertThat(jdbc.queryForObject(
                "SELECT SUM(amount) FROM ledger_entries WHERE cat_id = ?", Long.class, pumpkin)).isZero();
    }
}
