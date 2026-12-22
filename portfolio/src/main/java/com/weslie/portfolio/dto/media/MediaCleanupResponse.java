package com.weslie.portfolio.dto.media;

import java.util.List;

public record MediaCleanupResponse(int attempted, int deleted, int failed, List<Result> items) {

    public record Result(Long id, boolean deleted, String errorCode) {}
}
