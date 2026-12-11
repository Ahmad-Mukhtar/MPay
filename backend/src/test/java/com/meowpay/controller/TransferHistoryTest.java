package com.meowpay.controller;

import com.meowpay.support.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TransferHistoryTest extends IntegrationTest {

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

        mockMvc.perform(get("/api/cats/{id}/transfers", whiskers))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[*].amount", contains(20, 10)))
                .andExpect(jsonPath("$[0].fromCatName").value("Luna"))
                .andExpect(jsonPath("$[0].toCatName").value("Whiskers"))
                .andExpect(jsonPath("$[1].toCatName").value("Mittens"));
    }

    @Test
    void includesDeclinedTransfers() throws Exception {
        postTransfer("h-declined", mittens, whiskers, 10_000).andExpect(status().isUnprocessableEntity());

        mockMvc.perform(get("/api/cats/{id}/transfers", mittens))
                .andExpect(jsonPath("$[0].status").value("DECLINED"))
                .andExpect(jsonPath("$[0].failureCode").value("INSUFFICIENT_FUNDS"));
    }

    @Test
    void respectsLimit() throws Exception {
        postTransfer("h-a", whiskers, mittens, 1).andExpect(status().isCreated());
        postTransfer("h-b", whiskers, mittens, 2).andExpect(status().isCreated());

        mockMvc.perform(get("/api/cats/{id}/transfers", whiskers).param("limit", "1"))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].amount").value(2));
    }

    @Test
    void rejectsOutOfRangeLimit() throws Exception {
        mockMvc.perform(get("/api/cats/{id}/transfers", whiskers).param("limit", "101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void unknownCatIsNotFound() throws Exception {
        mockMvc.perform(get("/api/cats/{id}/transfers", 999_999))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CAT_NOT_FOUND"));
    }
}
