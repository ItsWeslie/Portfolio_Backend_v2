package com.weslie.portfolio.controller.dashboard;

import com.weslie.portfolio.api.APIConstants;
import com.weslie.portfolio.dto.api.PageResponse;
import com.weslie.portfolio.dto.profile.SocialLinkRequest;
import com.weslie.portfolio.dto.profile.SocialLinkResponse;
import com.weslie.portfolio.service.dashboard.SocialLinkService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(APIConstants.SOCIAL_LINK)
@RequiredArgsConstructor
public class SocialLinkController {

    private final SocialLinkService service;

    @GetMapping
    public ResponseEntity<PageResponse<SocialLinkResponse>> getSocialLinks(@RequestParam(defaultValue = "0") int page,
                                                       @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity
                .ok()
                .cacheControl(CacheControl.noStore())
                .body(service.getSocialLinks(page, size));
    }

    @GetMapping("/{id}")
    public ResponseEntity<SocialLinkResponse> getSocialLinkById(@PathVariable Long id) {
        return ResponseEntity
                .ok()
                .cacheControl(CacheControl.noStore())
                .body(service.getSocialLinkById(id));
    }

    @PostMapping
    public ResponseEntity<SocialLinkResponse> create(@Valid @RequestBody SocialLinkRequest request) {
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore())
                .body(service.create(request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<SocialLinkResponse> update(@PathVariable Long id, @Valid @RequestBody SocialLinkRequest request) {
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
