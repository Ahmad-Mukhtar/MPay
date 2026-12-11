package com.meowpay.support;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Base for tests that need the full app on a real Postgres. Every test starts from the seeded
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
        jdbc.update("""
                UPDATE cats c SET balance = l.amount
                FROM ledger_entries l
                WHERE l.cat_id = c.id AND l.entry_type = 'OPENING'
                """);
    }

    protected long catIdByName(String name) {
        return jdbc.queryForObject("SELECT id FROM cats WHERE name = ?", Long.class, name);
    }

    protected long balanceOf(long catId) {
        return jdbc.queryForObject("SELECT balance FROM cats WHERE id = ?", Long.class, catId);
    }
}
