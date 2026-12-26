package com.weslie.portfolio.exception;

import org.springframework.http.HttpStatus;

public enum ErrorCode {
    BAD_REQUEST(HttpStatus.BAD_REQUEST, "Invalid request"),
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "Invalid email or password"),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "Authentication required"),
    FORBIDDEN(HttpStatus.FORBIDDEN, "Access denied"),
    TOO_MANY_REQUESTS(HttpStatus.TOO_MANY_REQUESTS, "Too many login attempts. Try again later."),
    INVALID_FILE(HttpStatus.BAD_REQUEST, "Invalid file"),
    INVALID_FILE_NAME(HttpStatus.BAD_REQUEST, "Invalid filename"),
    FILE_TOO_LARGE(HttpStatus.CONTENT_TOO_LARGE, "File exceeds the allowed size"),
    UNSUPPORTED_FILE_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "File type is not supported"),
    STORAGE_NOT_CONFIGURED(HttpStatus.SERVICE_UNAVAILABLE, "Blob storage token is missing"),
    STORAGE_ACCESS_DENIED(HttpStatus.BAD_GATEWAY, "Blob storage rejected the configured credentials"),
    STORAGE_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "Storage is temporarily unavailable"),
    STORAGE_INVALID_RESPONSE(HttpStatus.BAD_GATEWAY, "Unexpected response from blob storage"),
    NOT_FOUND(HttpStatus.NOT_FOUND, "Resource not found"),
    CONFLICT(HttpStatus.CONFLICT, "Resource conflicts with its current state");

    private final HttpStatus status;
    private final String message;

    ErrorCode(HttpStatus status, String message) {
        this.status = status;
        this.message = message;
    }

    public HttpStatus status() {
        return status;
    }

    public String message() {
        return message;
    }
}
