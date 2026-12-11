package com.meowpay.repository;

import com.meowpay.entity.TopUp;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface TopUpRepository extends JpaRepository<TopUp, UUID> {

    Optional<TopUp> findByIdempotencyKey(String idempotencyKey);
}
