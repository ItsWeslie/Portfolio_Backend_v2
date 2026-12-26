package com.weslie.portfolio.mapper;

import com.weslie.portfolio.dto.resume.ResumeRequest;
import com.weslie.portfolio.dto.resume.ResumeResponse;
import com.weslie.portfolio.model.Resume;
import com.weslie.portfolio.validation.MediaValidator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ResumeMapper {

    private final MediaValidator media;

    public void apply(Resume item, ResumeRequest request) {
        item.setTitle(request.title().strip());
        item.setDocument(media.resume(request.documentId()));
    }

    public ResumeResponse response(Resume item) {
        return new ResumeResponse(item.getId(),
                item.getTitle(),
                item.getDocument().getId(),
                item.isActive(),
                item.getCreatedAt(),
                item.getUpdatedAt());
    }

}
