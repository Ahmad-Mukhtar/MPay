package com.meowpay.service;

import com.meowpay.dto.response.CatResponse;
import com.meowpay.entity.Cat;
import com.meowpay.exception.ErrorCode;
import com.meowpay.exception.MeowPayException;
import com.meowpay.mapper.CatMapper;
import com.meowpay.repository.CatRepository;
import com.meowpay.service.model.CatName;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class CatService {

    private static final Logger log = LoggerFactory.getLogger(CatService.class);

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

    @Transactional
    public CatResponse createCat(String requestedName) {
        String name = CatName.of(requestedName).value();
        if (catRepository.existsByName(name)) {
            throw nameTaken(name);
        }
        Cat cat;
        try {
            cat = catRepository.saveAndFlush(Cat.named(name));
        } catch (DataIntegrityViolationException e) {
            // Two requests for the same new name can both pass the check above; the UNIQUE
            // index lets one win and this one gets the same answer a later request would.
            throw nameTaken(name);
        }
        log.atInfo().addKeyValue("catId", cat.getId()).log("Cat created");
        return CatMapper.toResponse(cat);
    }

    @Transactional(readOnly = true)
    public void requireExists(long catId) {
        if (!catRepository.existsById(catId)) {
            throw new MeowPayException(ErrorCode.CAT_NOT_FOUND, "Cat " + catId + " does not exist");
        }
    }

    private static MeowPayException nameTaken(String name) {
        return new MeowPayException(ErrorCode.CAT_NAME_TAKEN, "A cat named " + name + " already exists");
    }
}
