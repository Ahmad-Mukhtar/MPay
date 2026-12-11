package com.meowpay.service;

import com.meowpay.dto.response.CatResponse;
import com.meowpay.exception.ErrorCode;
import com.meowpay.exception.MeowPayException;
import com.meowpay.mapper.CatMapper;
import com.meowpay.repository.CatRepository;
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
                .map(CatMapper::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public void requireExists(long catId) {
        if (!catRepository.existsById(catId)) {
            throw new MeowPayException(ErrorCode.CAT_NOT_FOUND, "Cat " + catId + " does not exist");
        }
    }
}
