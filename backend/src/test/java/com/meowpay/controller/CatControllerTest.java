package com.meowpay.controller;

import com.meowpay.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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

    @Test
    void createsCatWithZeroBalance() throws Exception {
        postCat("{\"name\":\"  Pumpkin  \"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id", notNullValue()))
                .andExpect(jsonPath("$.name").value("Pumpkin"))
                .andExpect(jsonPath("$.balance").value(0));

        mockMvc.perform(get("/api/cats"))
                .andExpect(jsonPath("$", hasSize(6)))
                .andExpect(jsonPath("$[*].name", hasItem("Pumpkin")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Luna", "luna", "LUNA"})
    void rejectsNameAlreadyTakenIgnoringCase(String name) throws Exception {
        postCat("{\"name\":\"" + name + "\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CAT_NAME_TAKEN"));

        assertThat(countRows("cats")).isEqualTo(5);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"name\":\"\"}", "{\"name\":\"   \"}", "{}"})
    void rejectsBlankName(String json) throws Exception {
        postCat(json)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value("name"));
    }

    @Test
    void rejectsOverlongName() throws Exception {
        postCat("{\"name\":\"" + "x".repeat(51) + "\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "\\u3000",            // ideographic space: not blank to @NotBlank, empty after strip()
            "Lu\\u200Bna",        // zero-width space: invisible look-alike of an existing name
            "Bell\\u0007Cat",     // control character
            "-Dash",              // must start with a letter or digit
            "Cat<script>"})
    void rejectsNamesThatAreEmptyInvisibleOrUnusualAfterNormalizing(String jsonEscapedName) throws Exception {
        postCat("{\"name\":\"" + jsonEscapedName + "\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_CAT_NAME"));

        assertThat(countRows("cats")).isEqualTo(5);
    }

    @Test
    void normalizesFullWidthLookAlikeBeforeCheckingUniqueness() throws Exception {
        postCat("{\"name\":\"\\uFF2C\\uFF55\\uFF4E\\uFF41\"}") // "Ｌｕｎａ"
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CAT_NAME_TAKEN"));
    }

    @Test
    void collapsesInnerWhitespaceAndKeepsAccents() throws Exception {
        postCat("{\"name\":\"Sir   Zoë  O'Malley-Jr.\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Sir Zoë O'Malley-Jr."));
        postCat("{\"name\":\"Tab\\tCat\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Tab Cat"));
    }

    @Test
    void getsOneCat() throws Exception {
        long luna = catIdByName("Luna");

        mockMvc.perform(get("/api/cats/{id}", luna))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(luna))
                .andExpect(jsonPath("$.name").value("Luna"))
                .andExpect(jsonPath("$.balance").value(250));
    }

    @Test
    void getUnknownOrRemovedCatIsNotFound() throws Exception {
        mockMvc.perform(get("/api/cats/{id}", 999_999))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CAT_NOT_FOUND"));

        long ghost = createCat("Ghost");
        mockMvc.perform(delete("/api/cats/{id}", ghost)).andExpect(status().isNoContent());
        mockMvc.perform(get("/api/cats/{id}", ghost))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CAT_NOT_FOUND"));
    }

    @Test
    void ignoresClientSuppliedBalance() throws Exception {
        postCat("{\"name\":\"Rich Cat\",\"balance\":1000000}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.balance").value(0));
    }

    private ResultActions postCat(String json) throws Exception {
        return mockMvc.perform(post("/api/cats").contentType(MediaType.APPLICATION_JSON).content(json));
    }
}
