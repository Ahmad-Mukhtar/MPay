package com.meowpay.controller;

import com.meowpay.common.ApiHeaders;
import com.meowpay.support.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class IdempotencyTest extends IntegrationTest {

    private long whiskers;
    private long mittens;
    private long shadow;

    @BeforeEach
    void setUp() {
        whiskers = catIdByName("Whiskers"); // 500
        mittens = catIdByName("Mittens");   // 300
        shadow = catIdByName("Shadow");     // 50
    }

    @Test
    void retryWithSameKeyReturnsOriginalResultAndMovesTreatsOnce() throws Exception {
        String original = postTransfer("retry-1", whiskers, mittens, 100)
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        String replay = postTransfer("retry-1", whiskers, mittens, 100)
                .andExpect(status().isCreated())
                .andExpect(header().string(ApiHeaders.IDEMPOTENT_REPLAYED, "true"))
                .andReturn().getResponse().getContentAsString();

        assertThat(replay).isEqualTo(original);
        assertThat(balanceOf(whiskers)).isEqualTo(400);
        assertThat(balanceOf(mittens)).isEqualTo(400);
        assertThat(countRows("transfers")).isEqualTo(1);
    }

    @Test
    void retryOfDeclinedTransferStaysDeclinedEvenAfterSenderIsFunded() throws Exception {
        String original = postTransfer("declined-1", shadow, whiskers, 80)
                .andExpect(status().isUnprocessableEntity())
                .andReturn().getResponse().getContentAsString();

        // Shadow can now afford it, but the same key must still mean the same (declined) answer.
        postTransfer("funding", whiskers, shadow, 100).andExpect(status().isCreated());

        String replay = postTransfer("declined-1", shadow, whiskers, 80)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(header().string(ApiHeaders.IDEMPOTENT_REPLAYED, "true"))
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_FUNDS"))
                .andReturn().getResponse().getContentAsString();

        assertThat(replay).isEqualTo(original);
        assertThat(balanceOf(shadow)).isEqualTo(150);
    }

    @Test
    void reusingKeyWithDifferentPayloadIsConflictAndMovesNothing() throws Exception {
        postTransfer("reused", whiskers, mittens, 100).andExpect(status().isCreated());

        postTransfer("reused", whiskers, mittens, 999)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_CONFLICT"));
        postTransfer("reused", whiskers, shadow, 100)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_CONFLICT"));

        assertThat(balanceOf(whiskers)).isEqualTo(400);
        assertThat(balanceOf(shadow)).isEqualTo(50);
        assertThat(countRows("transfers")).isEqualTo(1);
    }

    @Test
    void keysDifferingOnlyInCaseAreDifferentKeys() throws Exception {
        postTransfer("Key-ABC", whiskers, mittens, 10).andExpect(status().isCreated());

        postTransfer("key-abc", whiskers, mittens, 10)
                .andExpect(status().isCreated())
                .andExpect(header().doesNotExist(ApiHeaders.IDEMPOTENT_REPLAYED));

        assertThat(countRows("transfers")).isEqualTo(2);
        assertThat(balanceOf(whiskers)).isEqualTo(480);
    }

    @Test
    void validationFailuresDoNotConsumeTheKey() throws Exception {
        postTransfer("fix-and-resend", whiskers, whiskers, 10).andExpect(status().isUnprocessableEntity());

        postTransfer("fix-and-resend", whiskers, mittens, 10).andExpect(status().isCreated());
    }
}
