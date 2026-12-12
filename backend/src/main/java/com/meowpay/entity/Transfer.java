package com.meowpay.entity;

import com.meowpay.exception.ErrorCode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import org.hibernate.annotations.Check;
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
@Table(name = "transfers",
        uniqueConstraints = @UniqueConstraint(name = "uq_transfers_idempotency_key", columnNames = "idempotency_key"),
        // History is read per cat, newest first, from either side of the transfer.
        indexes = {
                @Index(name = "idx_transfers_from_created", columnList = "from_cat_id, created_at"),
                @Index(name = "idx_transfers_to_created", columnList = "to_cat_id, created_at")
        })
@Check(name = "chk_transfers_amount_positive", constraints = "amount > 0")
@Check(name = "chk_transfers_not_self", constraints = "from_cat_id <> to_cat_id")
@Check(name = "chk_transfers_failure_code", constraints = """
        (status = 'COMPLETED' AND failure_code IS NULL)
        OR (status = 'DECLINED' AND failure_code IS NOT NULL)""")
public class Transfer {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(length = 36)
    private UUID id;

    @Column(name = "idempotency_key", nullable = false, columnDefinition = IdempotencyColumns.KEY)
    private String idempotencyKey;

    @Column(name = "request_hash", nullable = false, columnDefinition = IdempotencyColumns.HASH)
    private String requestHash;

    @Column(name = "from_cat_id", nullable = false)
    private long fromCatId;

    @Column(name = "to_cat_id", nullable = false)
    private long toCatId;

    // Read-only and never loaded: they exist so Hibernate creates the foreign keys to cats.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "from_cat_id", insertable = false, updatable = false,
            foreignKey = @ForeignKey(name = "fk_transfers_from_cat"))
    private Cat fromCat;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "to_cat_id", insertable = false, updatable = false,
            foreignKey = @ForeignKey(name = "fk_transfers_to_cat"))
    private Cat toCat;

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
