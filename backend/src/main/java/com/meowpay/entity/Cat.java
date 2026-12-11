package com.meowpay.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * A cat's wallet. {@code balance} is a whole number of treats; treats are indivisible, so a
 * {@code long} is exact and needs no rounding rules.
 */
@Entity
@Table(name = "cats")
public class Cat {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String name;

    @Column(nullable = false)
    private long balance;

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
