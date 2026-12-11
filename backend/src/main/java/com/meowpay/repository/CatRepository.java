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

    List<Cat> findAllByOrderByNameAsc();

    /** Uses the column's collation, so the check is case-insensitive like the UNIQUE index. */
    boolean existsByName(String name);

    /**
     * {@code SELECT ... FOR UPDATE}: holds the row lock until the surrounding transaction ends,
     * so no other transaction can read-modify-write this balance in the meantime.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Cat c where c.id = :id")
    Optional<Cat> findByIdForUpdate(@Param("id") Long id);
}
