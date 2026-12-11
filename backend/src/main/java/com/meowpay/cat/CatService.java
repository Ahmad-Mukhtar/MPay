package com.meowpay.cat;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class CatService {

    private final CatRepository catRepository;

    public CatService(CatRepository catRepository) {
        this.catRepository = catRepository;
    }

    @Transactional(readOnly = true)
    public List<CatResponse> listCats() {
        return catRepository.findAllByOrderByNameAsc().stream()
                .map(CatResponse::from)
                .toList();
    }
}
