package com.meowpay.repository;

import com.meowpay.entity.Cat;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CatRepository extends JpaRepository<Cat, Long> {

    List<Cat> findAllByDeletedAtIsNullOrderByNameAsc();

    boolean existsByIdAndDeletedAtIsNull(long id);

    /**
     * Includes deleted cats, whose names stay reserved by the UNIQUE index. Uses the column's
     * collation, so the check is case-insensitive like the index.
     */
    boolean existsByName(String name);

    /**
     * {@code SELECT ... FOR UPDATE}: holds the row lock until the surrounding transaction ends,
     * so no other transaction can read-modify-write this balance in the meantime. Returns
     * deleted cats too: callers decide, while holding the lock, whether the cat is usable.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Cat c where c.id = :id")
    Optional<Cat> findByIdForUpdate(@Param("id") Long id);
}
