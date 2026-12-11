package com.meowpay.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

/** Audit record of treats added to a cat. Written once, never changed; also the idempotency store. */
@Entity
@Immutable
@Table(name = "top_ups")
public class TopUp {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(length = 36)
    private UUID id;

    @Column(name = "idempotency_key", nullable = false, unique = true)
    private String idempotencyKey;

    @Column(name = "request_hash", nullable = false)
    private String requestHash;

    @Column(name = "cat_id", nullable = false)
    private long catId;

    @Column(nullable = false)
    private long amount;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected TopUp() {
        // for JPA
    }

    public static TopUp of(String idempotencyKey, String requestHash, long catId, long amount, Instant createdAt) {
        TopUp topUp = new TopUp();
        topUp.idempotencyKey = idempotencyKey;
        topUp.requestHash = requestHash;
        topUp.catId = catId;
        topUp.amount = amount;
        topUp.createdAt = createdAt;
        return topUp;
    }

    public UUID getId() {
        return id;
    }

    public String getRequestHash() {
        return requestHash;
    }

    public long getCatId() {
        return catId;
    }

    public long getAmount() {
        return amount;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
