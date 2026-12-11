package com.meowpay.entity;

import com.meowpay.exception.ErrorCode;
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
 * The audit record of one transfer request and its outcome. Written once, never changed
 * ({@link Immutable}), and doubles as the idempotency store.
 */
@Entity
@Immutable
@Table(name = "transfers")
public class Transfer {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(length = 36)
    private UUID id;

    @Column(name = "idempotency_key", nullable = false, unique = true)
    private String idempotencyKey;

    @Column(name = "request_hash", nullable = false)
    private String requestHash;

    @Column(name = "from_cat_id", nullable = false)
    private long fromCatId;

    @Column(name = "to_cat_id", nullable = false)
    private long toCatId;

    @Column(nullable = false)
    private long amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TransferStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "failure_code")
    private ErrorCode failureCode;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Transfer() {
        // for JPA
    }

    private Transfer(String idempotencyKey, String requestHash, long fromCatId, long toCatId, long amount,
                     TransferStatus status, ErrorCode failureCode, Instant createdAt) {
        this.idempotencyKey = idempotencyKey;
        this.requestHash = requestHash;
        this.fromCatId = fromCatId;
        this.toCatId = toCatId;
        this.amount = amount;
        this.status = status;
        this.failureCode = failureCode;
        this.createdAt = createdAt;
    }

    public static Transfer completed(String idempotencyKey, String requestHash, long fromCatId, long toCatId,
                                     long amount, Instant createdAt) {
        return new Transfer(idempotencyKey, requestHash, fromCatId, toCatId, amount,
                TransferStatus.COMPLETED, null, createdAt);
    }

    public static Transfer declined(String idempotencyKey, String requestHash, long fromCatId, long toCatId,
                                    long amount, ErrorCode reason, Instant createdAt) {
        return new Transfer(idempotencyKey, requestHash, fromCatId, toCatId, amount,
                TransferStatus.DECLINED, reason, createdAt);
    }

    public UUID getId() {
        return id;
    }

    public String getRequestHash() {
        return requestHash;
    }

    public long getFromCatId() {
        return fromCatId;
    }

    public long getToCatId() {
        return toCatId;
    }

    public long getAmount() {
        return amount;
    }

    public TransferStatus getStatus() {
        return status;
    }

    public ErrorCode getFailureCode() {
        return failureCode;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
