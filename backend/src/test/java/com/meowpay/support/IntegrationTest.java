package com.meowpay.support;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Base for tests that need the full app on a real MySQL. Every test starts from the seeded
 * state: transfer data is wiped and each balance is reset to its OPENING ledger entry.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
public abstract class IntegrationTest {

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected JdbcTemplate jdbc;

    @BeforeEach
    void resetToSeededState() {
        jdbc.update("DELETE FROM ledger_entries WHERE entry_type <> 'OPENING'");
        jdbc.update("DELETE FROM transfers");
        jdbc.update("DELETE FROM top_ups");
        jdbc.update("DELETE FROM withdrawals");
        // Cats created by a test have no OPENING entry; seeded cats always do.
        jdbc.update("""
                DELETE FROM cats
                WHERE id NOT IN (SELECT cat_id FROM ledger_entries WHERE entry_type = 'OPENING')
                """);
        jdbc.update("""
                UPDATE cats c
                JOIN ledger_entries l ON l.cat_id = c.id AND l.entry_type = 'OPENING'
                SET c.balance = l.amount, c.deleted_at = NULL
                """);
    }

    protected long catIdByName(String name) {
        return jdbc.queryForObject("SELECT id FROM cats WHERE name = ?", Long.class, name);
    }

    protected long balanceOf(long catId) {
        return jdbc.queryForObject("SELECT balance FROM cats WHERE id = ?", Long.class, catId);
    }

    protected ResultActions postTransfer(String idempotencyKey, long fromCatId, long toCatId, long amount)
            throws Exception {
        return postTransferJson(idempotencyKey,
                "{\"fromCatId\":%d,\"toCatId\":%d,\"amount\":%d}".formatted(fromCatId, toCatId, amount));
    }

    protected ResultActions postTransferJson(String idempotencyKey, String json) throws Exception {
        var request = post("/api/transfers").contentType(MediaType.APPLICATION_JSON).content(json);
        if (idempotencyKey != null) {
            request.header("Idempotency-Key", idempotencyKey);
        }
        return mockMvc.perform(request);
    }

    protected ResultActions postTopUp(String idempotencyKey, long catId, String amountJson) throws Exception {
        var request = post("/api/cats/{id}/top-ups", catId).contentType(MediaType.APPLICATION_JSON)
                .content("{\"amount\":" + amountJson + "}");
        if (idempotencyKey != null) {
            request.header("Idempotency-Key", idempotencyKey);
        }
        return mockMvc.perform(request);
    }

    protected ResultActions postWithdrawal(String idempotencyKey, long catId, String amountJson) throws Exception {
        var request = post("/api/cats/{id}/withdrawals", catId).contentType(MediaType.APPLICATION_JSON)
                .content("{\"amount\":" + amountJson + "}");
        if (idempotencyKey != null) {
            request.header("Idempotency-Key", idempotencyKey);
        }
        return mockMvc.perform(request);
    }

    protected long createCat(String name) throws Exception {
        String body = mockMvc.perform(post("/api/cats").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\"}"))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.<Number>read(body, "$.id").longValue();
    }

    protected long countRows(String table) {
        return jdbc.queryForObject("SELECT count(*) FROM " + table, Long.class);
    }
}
