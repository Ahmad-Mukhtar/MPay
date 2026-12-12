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
 * Audit record of treats taken out of a cat's jar, completed or declined. Written once, never
 * changed; also the idempotency store.
 */
@Entity
@Immutable
@Table(name = "withdrawals")
public class Withdrawal {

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

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TransferStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "failure_code")
    private ErrorCode failureCode;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Withdrawal() {
        // for JPA
    }

    private Withdrawal(String idempotencyKey, String requestHash, long catId, long amount,
                       TransferStatus status, ErrorCode failureCode, Instant createdAt) {
        this.idempotencyKey = idempotencyKey;
        this.requestHash = requestHash;
        this.catId = catId;
        this.amount = amount;
        this.status = status;
        this.failureCode = failureCode;
        this.createdAt = createdAt;
    }

    public static Withdrawal completed(String idempotencyKey, String requestHash, long catId, long amount,
                                       Instant createdAt) {
        return new Withdrawal(idempotencyKey, requestHash, catId, amount, TransferStatus.COMPLETED, null, createdAt);
    }

    public static Withdrawal declined(String idempotencyKey, String requestHash, long catId, long amount,
                                      ErrorCode reason, Instant createdAt) {
        return new Withdrawal(idempotencyKey, requestHash, catId, amount, TransferStatus.DECLINED, reason, createdAt);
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
