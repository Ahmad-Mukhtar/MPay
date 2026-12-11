package com.meowpay.transfer;

import com.meowpay.common.error.ErrorCode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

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

    private Transfer(IdempotencyKey key, TransferCommand command, TransferStatus status,
                     ErrorCode failureCode, Instant createdAt) {
        this.idempotencyKey = key.value();
        this.requestHash = command.requestHash();
        this.fromCatId = command.fromCatId();
        this.toCatId = command.toCatId();
        this.amount = command.amount();
        this.status = status;
        this.failureCode = failureCode;
        this.createdAt = createdAt;
    }

    static Transfer completed(IdempotencyKey key, TransferCommand command, Instant createdAt) {
        return new Transfer(key, command, TransferStatus.COMPLETED, null, createdAt);
    }

    static Transfer declined(IdempotencyKey key, TransferCommand command, ErrorCode reason, Instant createdAt) {
        return new Transfer(key, command, TransferStatus.DECLINED, reason, createdAt);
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
