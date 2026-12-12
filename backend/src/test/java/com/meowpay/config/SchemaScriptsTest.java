package com.meowpay.config;

import com.meowpay.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import javax.sql.DataSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * schema.sql and data.sql run on every startup, so running them on a database that is already
 * in use must change nothing: no duplicate seed cats, no extra ledger entries, and no OPENING
 * entry for a cat that was created through the API.
 */
class SchemaScriptsTest extends IntegrationTest {

    @Autowired
    private DataSource dataSource;

    @Test
    void seedsTheFiveDemoCatsWithMatchingOpeningEntries() {
        assertThat(jdbc.queryForList("SELECT name FROM cats ORDER BY id", String.class))
                .containsExactly("Whiskers", "Mittens", "Luna", "Oliver", "Shadow");
        assertThat(catsOutOfBalance()).isZero();
    }

    @Test
    void runningTheScriptsAgainChangesNothing() throws Exception {
        long created = createCat("Biscuit");
        postTopUp("again-top-up-1", created, "40").andExpect(status().is2xxSuccessful());
        long cats = countRows("cats");
        long ledgerEntries = countRows("ledger_entries");

        new ResourceDatabasePopulator(new ClassPathResource("schema.sql"), new ClassPathResource("data.sql"))
                .execute(dataSource);

        assertThat(countRows("cats")).isEqualTo(cats);
        assertThat(countRows("ledger_entries")).isEqualTo(ledgerEntries);
        assertThat(balanceOf(created)).isEqualTo(40);
        assertThat(catsOutOfBalance()).isZero();
    }

    private long catsOutOfBalance() {
        return jdbc.queryForObject("""
                SELECT count(*) FROM cats c
                LEFT JOIN (SELECT cat_id, SUM(amount) AS total FROM ledger_entries GROUP BY cat_id) l
                    ON l.cat_id = c.id
                WHERE c.balance <> COALESCE(l.total, 0)
                """, Long.class);
    }
}
