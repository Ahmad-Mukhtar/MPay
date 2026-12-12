package com.meowpay.entity;

import com.meowpay.support.IntegrationTest;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Hibernate creates the schema from the entities, so these checks read what MySQL actually
 * built: the safety rules must exist in the database, not only in the annotations.
 */
class GeneratedSchemaTest extends IntegrationTest {

    @Test
    void createsEveryCheckConstraint() {
        assertThat(jdbc.queryForList("""
                SELECT constraint_name FROM information_schema.table_constraints
                WHERE table_schema = DATABASE() AND constraint_type = 'CHECK'
                """, String.class))
                .contains(
                        "chk_cats_balance_non_negative", "chk_cats_deleted_empty",
                        "chk_transfers_amount_positive", "chk_transfers_not_self", "chk_transfers_failure_code",
                        "chk_top_ups_amount_positive",
                        "chk_withdrawals_amount_positive", "chk_withdrawals_failure_code",
                        "chk_ledger_shape");
    }

    @Test
    void createsEveryForeignKeyAndUniqueKey() {
        assertThat(jdbc.queryForList("""
                SELECT constraint_name FROM information_schema.table_constraints
                WHERE table_schema = DATABASE() AND constraint_type IN ('FOREIGN KEY', 'UNIQUE')
                """, String.class))
                .containsExactlyInAnyOrder(
                        "fk_transfers_from_cat", "fk_transfers_to_cat", "fk_top_ups_cat", "fk_withdrawals_cat",
                        "fk_ledger_cat", "fk_ledger_transfer", "fk_ledger_top_up", "fk_ledger_withdrawal",
                        "uq_cats_name", "uq_transfers_idempotency_key", "uq_top_ups_idempotency_key",
                        "uq_withdrawals_idempotency_key");
    }

    @Test
    void comparesIdempotencyKeysAndHashesCaseSensitively() {
        assertThat(jdbc.queryForList("""
                SELECT DISTINCT collation_name FROM information_schema.columns
                WHERE table_schema = DATABASE() AND column_name IN ('idempotency_key', 'request_hash')
                """, String.class))
                .containsExactly("ascii_bin");
    }

    @Test
    void createsTheActivityIndexes() {
        assertThat(jdbc.queryForList("""
                SELECT DISTINCT index_name FROM information_schema.statistics
                WHERE table_schema = DATABASE() AND index_name LIKE 'idx\\_%'
                """, String.class))
                .containsExactlyInAnyOrder("idx_transfers_from_created", "idx_transfers_to_created",
                        "idx_top_ups_cat_created", "idx_withdrawals_cat_created");
    }

    @Test
    void theDatabaseItselfRefusesImpossibleRows() {
        long luna = catIdByName("Luna");

        // MySQL reports a failed CHECK as error 3819, which Spring does not classify as an
        // integrity violation, so the assertions name the constraint that fired.
        assertThatThrownBy(() -> jdbc.update("UPDATE cats SET balance = -1 WHERE id = ?", luna))
                .hasMessageContaining("chk_cats_balance_non_negative");
        assertThatThrownBy(() -> jdbc.update("UPDATE cats SET deleted_at = NOW(6) WHERE id = ?", luna))
                .hasMessageContaining("chk_cats_deleted_empty");
        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO ledger_entries (cat_id, amount, entry_type, created_at) VALUES (?, -5, 'OPENING', NOW(6))",
                luna))
                .hasMessageContaining("chk_ledger_shape");
    }
}
