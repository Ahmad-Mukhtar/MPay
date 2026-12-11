package com.meowpay.controller;

import com.meowpay.support.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ActivityTest extends IntegrationTest {

    private long whiskers;
    private long mittens;
    private long luna;

    @BeforeEach
    void setUp() {
        whiskers = catIdByName("Whiskers");
        mittens = catIdByName("Mittens");
        luna = catIdByName("Luna");
    }

    @Test
    void listsSentAndReceivedTransfersNewestFirstWithNames() throws Exception {
        postTransfer("h-1", whiskers, mittens, 10).andExpect(status().isCreated());
        postTransfer("h-2", luna, whiskers, 20).andExpect(status().isCreated());
        postTransfer("h-3", mittens, luna, 30).andExpect(status().isCreated());

        mockMvc.perform(get("/api/cats/{id}/activity", whiskers))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[*].type", contains("TRANSFER", "TRANSFER")))
                .andExpect(jsonPath("$[*].amount", contains(20, 10)))
                .andExpect(jsonPath("$[0].fromCatName").value("Luna"))
                .andExpect(jsonPath("$[0].toCatName").value("Whiskers"))
                .andExpect(jsonPath("$[1].toCatName").value("Mittens"));
    }

    @Test
    void mergesTopUpsWithTransfersNewestFirst() throws Exception {
        postTopUp("a-top-1", whiskers, "5").andExpect(status().isCreated());
        postTransfer("a-send", whiskers, mittens, 7).andExpect(status().isCreated());
        postTopUp("a-top-2", whiskers, "9").andExpect(status().isCreated());
        postTopUp("a-top-mittens", mittens, "11").andExpect(status().isCreated());

        mockMvc.perform(get("/api/cats/{id}/activity", whiskers))
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[*].type", contains("TOP_UP", "TRANSFER", "TOP_UP")))
                .andExpect(jsonPath("$[*].amount", contains(9, 7, 5)))
                .andExpect(jsonPath("$[0].toCatName").value("Whiskers"))
                .andExpect(jsonPath("$[0].status").value("COMPLETED"))
                .andExpect(jsonPath("$[0].fromCatId").doesNotExist())
                .andExpect(jsonPath("$[0].fromCatName").doesNotExist());
    }

    @Test
    void limitAppliesAcrossBothKinds() throws Exception {
        postTransfer("l-1", whiskers, mittens, 1).andExpect(status().isCreated());
        postTopUp("l-2", whiskers, "2").andExpect(status().isCreated());
        postTransfer("l-3", whiskers, mittens, 3).andExpect(status().isCreated());
        postTopUp("l-4", whiskers, "4").andExpect(status().isCreated());

        mockMvc.perform(get("/api/cats/{id}/activity", whiskers).param("limit", "3"))
                .andExpect(jsonPath("$[*].amount", contains(4, 3, 2)));
    }

    @Test
    void includesDeclinedTransfers() throws Exception {
        postTransfer("h-declined", mittens, whiskers, 10_000).andExpect(status().isUnprocessableEntity());

        mockMvc.perform(get("/api/cats/{id}/activity", mittens))
                .andExpect(jsonPath("$[0].status").value("DECLINED"))
                .andExpect(jsonPath("$[0].failureCode").value("INSUFFICIENT_FUNDS"));
    }

    @Test
    void rejectsOutOfRangeLimit() throws Exception {
        mockMvc.perform(get("/api/cats/{id}/activity", whiskers).param("limit", "101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void unknownCatIsNotFound() throws Exception {
        mockMvc.perform(get("/api/cats/{id}/activity", 999_999))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CAT_NOT_FOUND"));
    }
}
