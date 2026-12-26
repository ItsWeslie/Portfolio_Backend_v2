package com.weslie.portfolio.service.publicportfolio;

import com.weslie.portfolio.dto.portfolio.*;
import com.weslie.portfolio.enums.MediaStatus;
import com.weslie.portfolio.exception.ApiException;
import com.weslie.portfolio.exception.ErrorCode;
import com.weslie.portfolio.model.Certification;
import com.weslie.portfolio.model.Education;
import com.weslie.portfolio.model.Experience;
import com.weslie.portfolio.model.MediaAsset;
import com.weslie.portfolio.model.Project;
import com.weslie.portfolio.model.Technology;
import com.weslie.portfolio.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PublicPortfolioService {

    private static final String PUBLISHED = "PUBLISHED";
    private static final Set<String> IMAGES = Set.of("image/jpeg", "image/png", "image/gif", "image/webp");
    private static final String PDF = "application/pdf";
    private static final Sort DISPLAY_ORDER = Sort.by("displayOrder", "id");
    private static final Comparator<LocalDate> RECENT_FIRST = Comparator.nullsLast(Comparator.reverseOrder());
    private static final Comparator<Technology> TECHNOLOGY_ORDER = Comparator
                    .comparingInt(Technology::getDisplayOrder)
                    .thenComparing(Technology::getId);
    private final ProfileRepo profiles;
    private final SocialLinkRepo socialLinks;
    private final ProjectRepo projects;
    private final TechnologyCategoryRepo categories;
    private final TechnologyRepo technologies;
    private final CertificationRepo certifications;
    private final ExperienceRepo experiences;
    private final EducationRepo education;
    private final ResumeRepo resumes;

    public PublicProfileResponse profile() {
        // One portfolio owner; the newest created profile is the public profile.
        var profile = profiles.findFirstByOrderByIdDesc()
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));

        var links = socialLinks
                .findAllByProfile_IdOrderByDisplayOrderAscIdAsc(profile.getId())
                .stream()
                .map(link ->
                        new PublicProfileResponse
                                .SocialLink(
                                        link.getPlatform(),
                                        link.getUrl(),
                                        link.getDisplayOrder()))
                .toList();

        return new PublicProfileResponse(
                profile.getFullName(),
                profile.getDesignation(),
                profile.getBio(),
                profile.getLocation(),
                imageId(profile.getImage()),
                links);
    }

    public List<PublicProjectResponse> projects() {
        return projects.findAllByStatusOrderByDisplayOrderAscIdAsc(PUBLISHED)
                .stream()
                .map(this::projectResponse)
                .toList();
    }

    public PublicProjectResponse project(String slug) {
        return projects
                .findBySlugAndStatus(slug, PUBLISHED)
                .map(this::projectResponse)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    }

    public List<PublicTechnologyCategoryResponse> technologies() {

        var grouped = technologies.findAll(DISPLAY_ORDER)
                .stream()
                .collect(Collectors.groupingBy(
                technology -> technology.getCategory().getId(),
                Collectors
                        .mapping(this::technologyResponse, Collectors.toList())));

        return categories
                .findAll(DISPLAY_ORDER)
                .stream()
                .map(category ->
                        new PublicTechnologyCategoryResponse(category.getId(), category.getName(),
                        category
                                .getDisplayOrder(),
                                grouped.getOrDefault(category.getId(), List.of())))
                .toList();
    }

    public List<PublicCertificationResponse> certifications() {

        return certifications
                .findAll()
                .stream()
                .sorted(Comparator.comparing(Certification::getIssuedDate, RECENT_FIRST)
                        .thenComparing(Certification::getId, Comparator.reverseOrder()))
                .map(item ->
                        new PublicCertificationResponse(
                                item.getId(),
                                item.getName(),
                                item.getIssuer(),
                                item.getIssuedDate(),
                                item.getExpiryDate(),
                                item.getCredentialUrl(),
                                certificateId(item.getDocument())))
                .toList();
    }

    public List<PublicExperienceResponse> experiences() {

        return experiences
                .findAll()
                .stream()
                .sorted(Comparator.comparing(Experience::isCurrentJob).reversed()
                        .thenComparing(Experience::getStartDate, RECENT_FIRST)
                        .thenComparing(Experience::getId, Comparator.reverseOrder()))
                .map(item ->
                        new PublicExperienceResponse(
                                item.getId(),
                                item.getCompany(),
                                item.getDesignation(),
                                item.getStartDate(),
                                item.getEndDate(),
                                item.getDescription(),
                                item.isCurrentJob()))
                .toList();
    }

    public List<PublicEducationResponse> education() {
        return education
                .findAll()
                .stream()
                .sorted(Comparator.comparing(Education::getStartDate, RECENT_FIRST)
                        .thenComparing(Education::getId, Comparator.reverseOrder()))
                .map(item ->
                        new PublicEducationResponse(
                                item.getId(),
                                item.getInstitution(),
                                item.getDegree(),
                                item.getSpecialization(),
                                item.getStartDate(),
                                item.getEndDate(),
                                item.getDescription()))
                .toList();
    }

    public PublicResumeResponse resume() {

        var item = resumes.findByActiveTrue()
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));

        var document = item.getDocument();

        if (!ready(document) || !PDF.equals(document.getContentType())) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }

        return new PublicResumeResponse(item.getTitle(), document.getId());
    }

    private PublicProjectResponse projectResponse(Project item) {

        var stack = item.getTechnologies()
                .stream()
                .sorted(TECHNOLOGY_ORDER)
                .map(this::technologyResponse)
                .toList();

        return new PublicProjectResponse(
                item.getId(),
                item.getTitle(),
                item.getSlug(),
                item.getDescription(),
                item.getGithubUrl(),
                item.getLiveUrl(),
                imageId(item.getImage()),
                item.getDisplayOrder(),
                stack);
    }

    private PublicTechnologyResponse technologyResponse(Technology technology) {
        return new PublicTechnologyResponse(
                technology.getId(),
                technology.getName(),
                technology.getIconKey(),
                technology.getDisplayOrder());
    }

    // Metadata only. Returning a referenced ID never grants file access.
    private Long imageId(MediaAsset asset) {
        return ready(asset) && IMAGES.contains(asset.getContentType()) ? asset.getId() : null;
    }

    private Long certificateId(MediaAsset asset) {
        return ready(asset) && (IMAGES.contains(asset.getContentType()) || PDF.equals(asset.getContentType()))
                ? asset.getId() : null;
    }

    private boolean ready(MediaAsset asset) {
        return asset != null && asset.getStatus() == MediaStatus.READY;
    }
}
