package com.meowpay.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

/**
 * One signed movement of treats on one cat's account. Debits are negative and credits positive,
 * so a cat's balance is always the plain sum of its entries. Each entry points at what caused
 * it: a transfer or a top-up. {@link Immutable}: Hibernate will insert these but never issue an
 * UPDATE for them.
 */
@Entity
@Immutable
@Table(name = "ledger_entries")
public class LedgerEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "cat_id", nullable = false)
    private long catId;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "transfer_id", length = 36)
    private UUID transferId;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "top_up_id", length = 36)
    private UUID topUpId;

    @Column(nullable = false)
    private long amount;

    @Enumerated(EnumType.STRING)
    @Column(name = "entry_type", nullable = false)
    private EntryType entryType;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected LedgerEntry() {
        // for JPA
    }

    private LedgerEntry(long catId, UUID transferId, UUID topUpId, long amount, EntryType entryType,
                        Instant createdAt) {
        this.catId = catId;
        this.transferId = transferId;
        this.topUpId = topUpId;
        this.amount = amount;
        this.entryType = entryType;
        this.createdAt = createdAt;
    }

    public static LedgerEntry debit(long catId, UUID transferId, long amount, Instant createdAt) {
        return new LedgerEntry(catId, transferId, null, Math.negateExact(amount), EntryType.DEBIT, createdAt);
    }

    public static LedgerEntry credit(long catId, UUID transferId, long amount, Instant createdAt) {
        return new LedgerEntry(catId, transferId, null, amount, EntryType.CREDIT, createdAt);
    }

    public static LedgerEntry topUp(long catId, UUID topUpId, long amount, Instant createdAt) {
        return new LedgerEntry(catId, null, topUpId, amount, EntryType.TOP_UP, createdAt);
    }
}
