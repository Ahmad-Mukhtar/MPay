package com.meowpay.controller;

import com.meowpay.support.IntegrationTest;
import org.junit.jupiter.api.Test;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CatControllerTest extends IntegrationTest {

    @Test
    void listsSeededCatsByNameWithBalances() throws Exception {
        mockMvc.perform(get("/api/cats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(5)))
                .andExpect(jsonPath("$[*].name", contains("Luna", "Mittens", "Oliver", "Shadow", "Whiskers")))
                .andExpect(jsonPath("$[0].balance").value(250));
    }
}
