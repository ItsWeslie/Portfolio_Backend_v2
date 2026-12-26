package com.weslie.portfolio.dto.media;

import org.springframework.http.MediaType;

public record DownloadedFile(String fileName, MediaType contentType, byte[] content) {}
