package com.meowpay.repository;

import com.meowpay.entity.TopUp;
import com.meowpay.repository.projection.TopUpActivityRow;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TopUpRepository extends JpaRepository<TopUp, UUID> {

    Optional<TopUp> findByIdempotencyKey(String idempotencyKey);

    @Query("""
            select new com.meowpay.repository.projection.TopUpActivityRow(
                u.id, u.catId, c.name, u.amount, u.createdAt)
            from TopUp u
            join Cat c on c.id = u.catId
            where u.catId = :catId
            order by u.createdAt desc, u.id desc
            """)
    List<TopUpActivityRow> findActivity(@Param("catId") long catId, Limit limit);
}
