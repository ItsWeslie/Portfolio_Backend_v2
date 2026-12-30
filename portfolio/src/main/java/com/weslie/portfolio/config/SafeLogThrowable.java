package com.weslie.portfolio.config;

/**
 * Keeps stack locations useful for diagnosis without logging exception messages
 * or nested causes, which may contain JDBC URLs, credentials, or other secrets.
 */
public final class SafeLogThrowable extends RuntimeException {

    private final String originalType;

    private SafeLogThrowable(Throwable original) {
        super("Exception details redacted", null, false, true);
        this.originalType = original.getClass().getName();
        setStackTrace(original.getStackTrace());
    }

    public static Throwable redact(Throwable original) {
        return original == null ? null : new SafeLogThrowable(original);
    }

    @Override
    public String toString() {
        return originalType + ": [message and cause redacted]";
    }
}
