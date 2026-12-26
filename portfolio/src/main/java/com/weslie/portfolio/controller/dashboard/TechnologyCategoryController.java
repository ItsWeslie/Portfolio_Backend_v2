package com.weslie.portfolio.controller.dashboard;

import com.weslie.portfolio.api.APIConstants;
import com.weslie.portfolio.dto.api.PageResponse;
import com.weslie.portfolio.dto.technology.TechnologyCategoryRequest;
import com.weslie.portfolio.dto.technology.TechnologyCategoryResponse;
import com.weslie.portfolio.service.dashboard.TechnologyCategoryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(APIConstants.TECHNOLOGY_CATEGORY)
@RequiredArgsConstructor
public class TechnologyCategoryController {

    private final TechnologyCategoryService service;

    @GetMapping
    public ResponseEntity<PageResponse<TechnologyCategoryResponse>> getTechnologyCategories(@RequestParam(defaultValue = "0") int page,
                                                       @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity
                .ok()
                .cacheControl(CacheControl.noStore())
                .body(service.getTechnologyCategories(page, size));
    }

    @GetMapping("/{id}")
    public ResponseEntity<TechnologyCategoryResponse> getTechnologyCategoryById(@PathVariable Long id) {
        return ResponseEntity
                .ok()
                .cacheControl(CacheControl.noStore())
                .body(service.getTechnologyCategoryById(id));
    }

    @PostMapping
    public ResponseEntity<TechnologyCategoryResponse> create(@Valid @RequestBody TechnologyCategoryRequest request) {
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore())
                .body(service.create(request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<TechnologyCategoryResponse> update(@PathVariable Long id, @Valid @RequestBody TechnologyCategoryRequest request) {
        return ResponseEntity
                .ok()
                .cacheControl(CacheControl.noStore())
                .body(service.update(id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity
                .noContent()
                .cacheControl(CacheControl.noStore())
                .build();
    }
}
