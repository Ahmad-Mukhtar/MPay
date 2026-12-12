package com.meowpay.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.Check;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

/**
 * One signed movement of treats on one cat's account. Debits are negative and credits positive,
 * so a cat's balance is always the plain sum of its entries. Each entry points at what caused
 * it: nothing (OPENING, a seeded starting balance), a transfer, a top-up or a withdrawal; the
 * CHECK constraint enforces that shape in the database. {@link Immutable}: Hibernate will insert
 * these but never issue an UPDATE for them.
 */
@Entity
@Immutable
@Table(name = "ledger_entries")
@Check(name = "chk_ledger_shape", constraints = """
        (entry_type = 'OPENING'
            AND transfer_id IS NULL AND top_up_id IS NULL AND withdrawal_id IS NULL AND amount > 0)
        OR (entry_type = 'TOP_UP'
            AND transfer_id IS NULL AND top_up_id IS NOT NULL AND withdrawal_id IS NULL AND amount > 0)
        OR (entry_type = 'WITHDRAWAL'
            AND transfer_id IS NULL AND top_up_id IS NULL AND withdrawal_id IS NOT NULL AND amount < 0)
        OR (entry_type = 'DEBIT'
            AND transfer_id IS NOT NULL AND top_up_id IS NULL AND withdrawal_id IS NULL AND amount < 0)
        OR (entry_type = 'CREDIT'
            AND transfer_id IS NOT NULL AND top_up_id IS NULL AND withdrawal_id IS NULL AND amount > 0)""")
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

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "withdrawal_id", length = 36)
    private UUID withdrawalId;

    // Read-only and never loaded: they exist so Hibernate creates the foreign keys.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cat_id", insertable = false, updatable = false,
            foreignKey = @ForeignKey(name = "fk_ledger_cat"))
    private Cat cat;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "transfer_id", insertable = false, updatable = false,
            foreignKey = @ForeignKey(name = "fk_ledger_transfer"))
    private Transfer transfer;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "top_up_id", insertable = false, updatable = false,
            foreignKey = @ForeignKey(name = "fk_ledger_top_up"))
    private TopUp topUp;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "withdrawal_id", insertable = false, updatable = false,
            foreignKey = @ForeignKey(name = "fk_ledger_withdrawal"))
    private Withdrawal withdrawal;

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

    private LedgerEntry(long catId, EntryType entryType, long amount, Instant createdAt) {
        this.catId = catId;
        this.amount = amount;
        this.entryType = entryType;
        this.createdAt = createdAt;
    }

    /** The starting balance of a seeded demo cat. */
    public static LedgerEntry opening(long catId, long amount, Instant createdAt) {
        return new LedgerEntry(catId, EntryType.OPENING, amount, createdAt);
    }

    public static LedgerEntry debit(long catId, UUID transferId, long amount, Instant createdAt) {
        LedgerEntry entry = new LedgerEntry(catId, EntryType.DEBIT, Math.negateExact(amount), createdAt);
        entry.transferId = transferId;
        return entry;
    }

    public static LedgerEntry credit(long catId, UUID transferId, long amount, Instant createdAt) {
        LedgerEntry entry = new LedgerEntry(catId, EntryType.CREDIT, amount, createdAt);
        entry.transferId = transferId;
        return entry;
    }

    public static LedgerEntry topUp(long catId, UUID topUpId, long amount, Instant createdAt) {
        LedgerEntry entry = new LedgerEntry(catId, EntryType.TOP_UP, amount, createdAt);
        entry.topUpId = topUpId;
        return entry;
    }

    public static LedgerEntry withdrawal(long catId, UUID withdrawalId, long amount, Instant createdAt) {
        LedgerEntry entry = new LedgerEntry(catId, EntryType.WITHDRAWAL, Math.negateExact(amount), createdAt);
        entry.withdrawalId = withdrawalId;
        return entry;
    }
}
