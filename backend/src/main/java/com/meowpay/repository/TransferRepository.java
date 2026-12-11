package com.meowpay.repository;

import com.meowpay.dto.response.TransferHistoryItem;
import com.meowpay.entity.Transfer;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TransferRepository extends JpaRepository<Transfer, UUID> {

    Optional<Transfer> findByIdempotencyKey(String idempotencyKey);

    /** Sent and received transfers, newest first; id breaks ties so the order is stable. */
    @Query("""
            select new com.meowpay.dto.response.TransferHistoryItem(
                t.id, t.fromCatId, sender.name, t.toCatId, recipient.name,
                t.amount, t.status, t.failureCode, t.createdAt)
            from Transfer t
            join Cat sender on sender.id = t.fromCatId
            join Cat recipient on recipient.id = t.toCatId
            where t.fromCatId = :catId or t.toCatId = :catId
            order by t.createdAt desc, t.id desc
            """)
    List<TransferHistoryItem> findHistory(@Param("catId") long catId, Limit limit);
}
