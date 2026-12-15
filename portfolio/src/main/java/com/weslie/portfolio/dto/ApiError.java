package com.weslie.portfolio.dto;

import java.util.List;

public record ApiError(
        int status,
        String code,
        String message,
        List<ValidationError> fieldErrors,
        String requestId
) {
    public ApiError {
        fieldErrors = List.copyOf(fieldErrors);
    }
}
