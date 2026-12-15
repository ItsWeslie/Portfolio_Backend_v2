package com.weslie.portfolio.dto;

/** Client-safe validation detail, without rejected values. */
public record ValidationError(String field, String message) {}
