package com.weslie.portfolio.mapper;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

@Component
public class PublicPortfolioMapper {
    // Avoid serving stale published content after an unpublish or resume switch.
    public <T> ResponseEntity<T> response(T content) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(content);
    }
}
