package com.meowpay.cat;

import com.meowpay.common.error.ErrorCode;
import com.meowpay.common.error.MeowPayException;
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

    @Transactional(readOnly = true)
    public void requireExists(long catId) {
        if (!catRepository.existsById(catId)) {
            throw new MeowPayException(ErrorCode.CAT_NOT_FOUND, "Cat " + catId + " does not exist");
        }
    }
}
