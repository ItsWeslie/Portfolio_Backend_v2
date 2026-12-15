package com.weslie.portfolio.dto.api;

/** Client-safe validation detail, without rejected values. */
public record ValidationError(String field, String message) {}
