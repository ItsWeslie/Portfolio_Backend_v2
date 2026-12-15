package com.weslie.portfolio.common.response;

/** Client-safe validation detail, without rejected values. */
public record ValidationError(String field, String message) {}
