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
 * Audit record of treats taken out of a cat's jar, completed or declined. Written once, never
 * changed; also the idempotency store.
 */
@Entity
@Immutable
@Table(name = "withdrawals",
        uniqueConstraints = @UniqueConstraint(name = "uq_withdrawals_idempotency_key", columnNames = "idempotency_key"),
        indexes = @Index(name = "idx_withdrawals_cat_created", columnList = "cat_id, created_at"))
@Check(name = "chk_withdrawals_amount_positive", constraints = "amount > 0")
@Check(name = "chk_withdrawals_failure_code", constraints = """
        (status = 'COMPLETED' AND failure_code IS NULL)
        OR (status = 'DECLINED' AND failure_code IS NOT NULL)""")
public class Withdrawal {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(length = 36)
    private UUID id;

    @Column(name = "idempotency_key", nullable = false, columnDefinition = IdempotencyColumns.KEY)
    private String idempotencyKey;

    @Column(name = "request_hash", nullable = false, columnDefinition = IdempotencyColumns.HASH)
    private String requestHash;

    @Column(name = "cat_id", nullable = false)
    private long catId;

    // Read-only and never loaded: it exists so Hibernate creates the foreign key to cats.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cat_id", insertable = false, updatable = false,
            foreignKey = @ForeignKey(name = "fk_withdrawals_cat"))
    private Cat cat;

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
