package com.weslie.portfolio.controller;

import com.weslie.portfolio.api.APIConstants;
import com.weslie.portfolio.dto.portfolio.*;
import com.weslie.portfolio.service.PublicPortfolioService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping(APIConstants.PUBLIC_API)
@RequiredArgsConstructor
public class PublicPortfolioController {

    private final PublicPortfolioService service;

    @GetMapping("/profile")
    public ResponseEntity<PublicProfileResponse> profile() {
        return response(service.profile());
    }

    @GetMapping("/projects")
    public ResponseEntity<List<PublicProjectResponse>> projects() {
        return response(service.projects());
    }

    @GetMapping("/projects/{slug}")
    public ResponseEntity<PublicProjectResponse> project(@PathVariable String slug) {
        return response(service.project(slug));
    }

    @GetMapping("/technologies")
    public ResponseEntity<List<PublicTechnologyCategoryResponse>> technologies() {
        return response(service.technologies());
    }

    @GetMapping("/certifications")
    public ResponseEntity<List<PublicCertificationResponse>> certifications() {
        return response(service.certifications());
    }

    @GetMapping("/experiences")
    public ResponseEntity<List<PublicExperienceResponse>> experiences() {
        return response(service.experiences());
    }

    @GetMapping("/education")
    public ResponseEntity<List<PublicEducationResponse>> education() {
        return response(service.education());
    }

    @GetMapping("/resume")
    public ResponseEntity<PublicResumeResponse> resume() {
        return response(service.resume());
    }

    // Avoid serving stale published content after an unpublish or resume switch.
    private <T> ResponseEntity<T> response(T content) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(content);
    }
}
