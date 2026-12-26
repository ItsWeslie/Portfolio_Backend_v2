package com.weslie.portfolio.controller.dashboard;

import com.weslie.portfolio.api.APIConstants;
import com.weslie.portfolio.dto.api.PageResponse;
import com.weslie.portfolio.dto.certification.CertificationRequest;
import com.weslie.portfolio.dto.certification.CertificationResponse;
import com.weslie.portfolio.service.dashboard.CertificationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(APIConstants.CERTIFICATION)
@RequiredArgsConstructor
public class CertificationController {

    private final CertificationService service;

    @GetMapping
    public ResponseEntity<PageResponse<CertificationResponse>> getCertifications(@RequestParam(defaultValue = "0") int page,
                                                       @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity
                .ok()
                .cacheControl(CacheControl.noStore())
                .body(service.getCertifications(page, size));
    }

    @GetMapping("/{id}")
    public ResponseEntity<CertificationResponse> getCertificationById(@PathVariable Long id) {
        return ResponseEntity
                .ok()
                .cacheControl(CacheControl.noStore())
                .body(service.getCertificationById(id));
    }

    @PostMapping
    public ResponseEntity<CertificationResponse> create(@Valid @RequestBody CertificationRequest request) {
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore())
                .body(service.create(request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<CertificationResponse> update(@PathVariable Long id, @Valid @RequestBody CertificationRequest request) {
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
