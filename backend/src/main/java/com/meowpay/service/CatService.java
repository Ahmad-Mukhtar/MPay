package com.meowpay.service;

import com.meowpay.dto.response.CatResponse;
import com.meowpay.entity.Cat;
import com.meowpay.exception.ErrorCode;
import com.meowpay.exception.MeowPayException;
import com.meowpay.mapper.CatMapper;
import com.meowpay.repository.CatRepository;
import com.meowpay.util.CatName;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
public class CatService {

    private static final Logger log = LoggerFactory.getLogger(CatService.class);

    private final CatRepository catRepository;
    private final Clock clock;

    public CatService(CatRepository catRepository, Clock clock) {
        this.catRepository = catRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<CatResponse> listCats() {
        return catRepository.findAllByDeletedAtIsNullOrderByNameAsc().stream()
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
                      throw nameTaken(name);
        }
        log.atInfo().addKeyValue("catId", cat.getId()).log("Cat created");
        return CatMapper.toResponse(cat);
    }

    @Transactional
    public void deleteCat(long catId) {
        Cat cat = catRepository.findByIdForUpdate(catId)
                .filter(found -> !found.isDeleted())
                .orElseThrow(() -> notFound(catId));
        if (cat.getBalance() != 0) {
            throw new MeowPayException(ErrorCode.CAT_HAS_BALANCE, cat.getName() + " still has "
                    + cat.getBalance() + " treats; send them to another cat before deleting it");
        }
        cat.markDeleted(Instant.now(clock).truncatedTo(ChronoUnit.MICROS));
        log.atInfo().addKeyValue("catId", catId).log("Cat deleted");
    }

    @Transactional(readOnly = true)
    public CatResponse getCat(long catId) {
        return catRepository.findById(catId)
                .filter(cat -> !cat.isDeleted())
                .map(CatMapper::toResponse)
                .orElseThrow(() -> notFound(catId));
    }

    @Transactional(readOnly = true)
    public void requireExists(long catId) {
        if (!catRepository.existsByIdAndDeletedAtIsNull(catId)) {
            throw notFound(catId);
        }
    }

    private static MeowPayException notFound(long catId) {
        return new MeowPayException(ErrorCode.CAT_NOT_FOUND, "Cat " + catId + " does not exist");
    }

    private static MeowPayException nameTaken(String name) {
        return new MeowPayException(ErrorCode.CAT_NAME_TAKEN, "A cat named " + name + " already exists");
    }
}
