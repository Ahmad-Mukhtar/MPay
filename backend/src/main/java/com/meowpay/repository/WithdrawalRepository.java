package com.meowpay.repository;

import com.meowpay.entity.Withdrawal;
import com.meowpay.repository.projection.WithdrawalActivityRow;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WithdrawalRepository extends JpaRepository<Withdrawal, UUID> {

    Optional<Withdrawal> findByIdempotencyKey(String idempotencyKey);

    @Query("""
            select new com.meowpay.repository.projection.WithdrawalActivityRow(
                w.id, w.catId, c.name, w.amount, w.status, w.failureCode, w.createdAt)
            from Withdrawal w
            join Cat c on c.id = w.catId
            where w.catId = :catId
            order by w.createdAt desc, w.id desc
            """)
    List<WithdrawalActivityRow> findActivity(@Param("catId") long catId, Limit limit);
}
