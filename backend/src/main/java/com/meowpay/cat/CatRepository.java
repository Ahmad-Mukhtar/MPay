package com.meowpay.cat;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CatRepository extends JpaRepository<Cat, Long> {

    List<Cat> findAllByOrderByNameAsc();
}
