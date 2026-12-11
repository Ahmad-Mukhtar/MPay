package com.meowpay.controller;

import com.meowpay.support.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CatDeletionTest extends IntegrationTest {

    private long whiskers;
    private long shadow;

    @BeforeEach
    void setUp() {
        whiskers = catIdByName("Whiskers"); // 500
        shadow = catIdByName("Shadow");     // 50
    }

    @Test
    void deletesEmptyCatButKeepsItsRow() throws Exception {
        long ghost = createCat("Ghost");

        mockMvc.perform(delete("/api/cats/{id}", ghost)).andExpect(status().isNoContent());

        mockMvc.perform(get("/api/cats"))
                .andExpect(jsonPath("$", hasSize(5)))
                .andExpect(jsonPath("$[*].name", not(hasItem("Ghost"))));
        assertThat(jdbc.queryForObject("SELECT deleted_at IS NOT NULL FROM cats WHERE id = ?", Boolean.class, ghost))
                .isTrue();
    }

    @Test
    void deletedCatCanNoLongerSendReceiveOrBeDeletedAgain() throws Exception {
        long ghost = createCat("Ghost");
        mockMvc.perform(delete("/api/cats/{id}", ghost)).andExpect(status().isNoContent());

        postTransfer("to-ghost", whiskers, ghost, 10)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CAT_NOT_FOUND"));
        postTransfer("from-ghost", ghost, whiskers, 10)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CAT_NOT_FOUND"));
        mockMvc.perform(delete("/api/cats/{id}", ghost))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CAT_NOT_FOUND"));
        assertThat(balanceOf(whiskers)).isEqualTo(500);
    }

    @Test
    void refusesToDeleteCatThatStillHasTreats() throws Exception {
        mockMvc.perform(delete("/api/cats/{id}", shadow))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CAT_HAS_BALANCE"));

        mockMvc.perform(get("/api/cats")).andExpect(jsonPath("$", hasSize(5)));
    }

    @Test
    void historyOfOtherCatsKeepsTheDeletedCatsName() throws Exception {
        postTransfer("shadow-empties", shadow, whiskers, 50).andExpect(status().isCreated());
        mockMvc.perform(delete("/api/cats/{id}", shadow)).andExpect(status().isNoContent());

        mockMvc.perform(get("/api/cats/{id}/transfers", whiskers))
                .andExpect(jsonPath("$[0].fromCatName").value("Shadow"))
                .andExpect(jsonPath("$[0].amount").value(50));
    }

    @Test
    void deletedNameStaysReserved() throws Exception {
        long ghost = createCat("Ghost");
        mockMvc.perform(delete("/api/cats/{id}", ghost)).andExpect(status().isNoContent());

        mockMvc.perform(post("/api/cats").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Ghost\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CAT_NAME_TAKEN"));
    }

    @Test
    void unknownCatIsNotFound() throws Exception {
        mockMvc.perform(delete("/api/cats/{id}", 999_999))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CAT_NOT_FOUND"));
    }
}
