package com.weslie.portfolio.controller.portfolio;

import com.weslie.portfolio.api.APIConstants;
import com.weslie.portfolio.dto.portfolio.*;
import com.weslie.portfolio.mapper.PublicPortfolioMapper;
import com.weslie.portfolio.service.publicportfolio.PublicPortfolioService;
import lombok.RequiredArgsConstructor;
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
    private final PublicPortfolioMapper mapper;

    @GetMapping("/profile")
    public ResponseEntity<PublicProfileResponse> profile() {
        return mapper.response(service.profile());
    }

    @GetMapping("/projects")
    public ResponseEntity<List<PublicProjectResponse>> projects() {
        return mapper.response(service.projects());
    }

    @GetMapping("/projects/{slug}")
    public ResponseEntity<PublicProjectResponse> project(@PathVariable String slug) {
        return mapper.response(service.project(slug));
    }

    @GetMapping("/technologies")
    public ResponseEntity<List<PublicTechnologyCategoryResponse>> technologies() {
        return mapper.response(service.technologies());
    }

    @GetMapping("/certifications")
    public ResponseEntity<List<PublicCertificationResponse>> certifications() {
        return mapper.response(service.certifications());
    }

    @GetMapping("/experiences")
    public ResponseEntity<List<PublicExperienceResponse>> experiences() {
        return mapper.response(service.experiences());
    }

    @GetMapping("/education")
    public ResponseEntity<List<PublicEducationResponse>> education() {
        return mapper.response(service.education());
    }

    @GetMapping("/resume")
    public ResponseEntity<PublicResumeResponse> resume() {
        return mapper.response(service.resume());
    }
}
