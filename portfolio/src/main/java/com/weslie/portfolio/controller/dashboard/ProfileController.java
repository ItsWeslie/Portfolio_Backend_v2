package com.weslie.portfolio.controller.dashboard;

import com.weslie.portfolio.api.APIConstants;
import com.weslie.portfolio.dto.api.PageResponse;
import com.weslie.portfolio.dto.profile.ProfileRequest;
import com.weslie.portfolio.dto.profile.ProfileResponse;
import com.weslie.portfolio.service.dashboard.ProfileService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(APIConstants.PROFILE)
@RequiredArgsConstructor
public class ProfileController {

    private final ProfileService service;

    @GetMapping
    public ResponseEntity<PageResponse<ProfileResponse>> getProfiles(@RequestParam(defaultValue = "0") int page,
                                                       @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity
                .ok()
                .cacheControl(CacheControl.noStore())
                .body(service.getProfiles(page, size));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ProfileResponse> getProfileById(@PathVariable Long id) {
        return ResponseEntity
                .ok()
                .cacheControl(CacheControl.noStore())
                .body(service.getProfileById(id));
    }

    @PostMapping
    public ResponseEntity<ProfileResponse> create(@Valid @RequestBody ProfileRequest request) {
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore())
                .body(service.create(request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ProfileResponse> update(@PathVariable Long id,
                                                  @Valid @RequestBody ProfileRequest request) {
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
