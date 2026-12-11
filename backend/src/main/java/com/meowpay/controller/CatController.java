package com.meowpay.controller;

import com.meowpay.dto.request.CreateCatRequest;
import com.meowpay.dto.response.CatResponse;
import com.meowpay.service.CatService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/cats")
public class CatController {

    private final CatService catService;

    public CatController(CatService catService) {
        this.catService = catService;
    }

    @GetMapping
    public List<CatResponse> listCats() {
        return catService.listCats();
    }

    @GetMapping("/{catId}")
    public CatResponse getCat(@PathVariable long catId) {
        return catService.getCat(catId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CatResponse createCat(@Valid @RequestBody CreateCatRequest request) {
        return catService.createCat(request.name());
    }

    /** Soft delete; only allowed when the cat has no treats left. */
    @DeleteMapping("/{catId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteCat(@PathVariable long catId) {
        catService.deleteCat(catId);
    }
}
