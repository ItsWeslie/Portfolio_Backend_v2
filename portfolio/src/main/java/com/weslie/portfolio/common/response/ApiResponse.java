package com.weslie.portfolio.common.response;

/** Optional envelope for successful JSON API responses; HTTP status stays in the response. */
public record ApiResponse<T>(String message, T data) {

    public static <T> ApiResponse<T> of(String message, T data) {
        return new ApiResponse<>(message, data);
    }
}
