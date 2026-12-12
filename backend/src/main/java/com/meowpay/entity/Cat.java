package com.meowpay.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import org.hibernate.annotations.Check;

import java.time.Instant;

/**
 * A cat's wallet. {@code balance} is a whole number of treats; treats are indivisible, so a
 * {@code long} is exact and needs no rounding rules. Hibernate creates the table from this class;
 * the CHECK constraints repeat the domain rules so the database refuses an impossible state
 * even if a bug slips past the code. Deleted names stay reserved by the unique key.
 */
@Entity
@Table(name = "cats", uniqueConstraints = @UniqueConstraint(name = "uq_cats_name", columnNames = "name"))
@Check(name = "chk_cats_balance_non_negative", constraints = "balance >= 0")
@Check(name = "chk_cats_deleted_empty", constraints = "deleted_at IS NULL OR balance = 0")
public class Cat {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 50)
    private String name;

    @Column(nullable = false)
    private long balance;

    /** Set when the cat is deleted; the row is kept so its history stays auditable. */
    @Column(name = "deleted_at")
    private Instant deletedAt;

    protected Cat() {
        // for JPA
    }

    /** A new wallet always starts empty; treats only arrive through ledgered money-in flows. */
    public static Cat named(String name) {
        Cat cat = new Cat();
        cat.name = name;
        cat.balance = 0;
        return cat;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public long getBalance() {
        return balance;
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    /**
     * Callers must check the balance first and report it to the user; this guard only catches a
     * programming error that would strand treats on a deleted cat.
     */
    public void markDeleted(Instant at) {
        if (balance != 0) {
            throw new IllegalStateException("Cannot delete cat " + id + " with a non-zero balance");
        }
        deletedAt = at;
    }

    public boolean canAfford(long amount) {
        return balance >= amount;
    }

    /**
     * Callers must check {@link #canAfford(long)} first; this guard only catches a programming
     * error, it is not how insufficient funds are reported to users.
     */
    public void debit(long amount) {
        requirePositive(amount);
        if (!canAfford(amount)) {
            throw new IllegalStateException("Debit would make balance negative for cat " + id);
        }
        balance -= amount;
    }

    public void credit(long amount) {
        requirePositive(amount);
        balance = Math.addExact(balance, amount);
    }

    private static void requirePositive(long amount) {
        if (amount <= 0) {
            throw new IllegalArgumentException("Amount must be positive");
        }
    }
}
