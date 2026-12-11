package com.meowpay.controller;

import com.meowpay.support.IntegrationTest;
import org.junit.jupiter.api.Test;

import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ApiDocsTest extends IntegrationTest {

    @Test
    void describesEveryEndpoint() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("MeowPay API"))
                .andExpect(jsonPath("$.paths['/api/cats'].get").exists())
                .andExpect(jsonPath("$.paths['/api/cats'].post").exists())
                .andExpect(jsonPath("$.paths['/api/cats/{catId}'].get").exists())
                .andExpect(jsonPath("$.paths['/api/cats/{catId}'].delete").exists())
                .andExpect(jsonPath("$.paths['/api/cats/{catId}/top-ups'].post").exists())
                .andExpect(jsonPath("$.paths['/api/cats/{catId}/withdrawals'].post").exists())
                .andExpect(jsonPath("$.paths['/api/transfers'].post").exists())
                .andExpect(jsonPath("$.paths['/api/cats/{catId}/activity'].get").exists());
    }

    @Test
    void documentsIdempotencyKeyAsRequired() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(jsonPath(
                        "$.paths['/api/cats/{catId}/withdrawals'].post.parameters[?(@.name == 'Idempotency-Key')].required",
                        hasItem(true)));
    }
}
