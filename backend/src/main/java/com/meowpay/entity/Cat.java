package com.meowpay.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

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

    @Column(name = "deleted_at")
    private Instant deletedAt;

    protected Cat() {
        // for JPA
    }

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


    public void markDeleted(Instant at) {
        if (balance != 0) {
            throw new IllegalStateException("Cannot delete cat " + id + " with a non-zero balance");
        }
        deletedAt = at;
    }

    public boolean canAfford(long amount) {
        return balance >= amount;
    }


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
