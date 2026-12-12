package com.meowpay.service;

import com.meowpay.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;

import static org.assertj.core.api.Assertions.assertThat;

class DemoDataSeederTest extends IntegrationTest {

    @Autowired
    private DemoDataSeeder seeder;

    @Test
    void seedsTheFiveDemoCatsWithMatchingOpeningEntries() {
        assertThat(jdbc.queryForList("SELECT name FROM cats ORDER BY id", String.class))
                .containsExactly("Whiskers", "Mittens", "Luna", "Oliver", "Shadow");
        assertThat(countRows("ledger_entries")).isEqualTo(5);
        assertThat(catsOutOfBalance()).isZero();
    }

    @Test
    void doesNothingOnALaterStart() throws Exception {
        createCat("Biscuit");
        long cats = countRows("cats");
        long ledgerEntries = countRows("ledger_entries");

        seeder.run(new DefaultApplicationArguments());

        assertThat(countRows("cats")).isEqualTo(cats);
        assertThat(countRows("ledger_entries")).isEqualTo(ledgerEntries);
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
