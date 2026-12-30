package com.weslie.portfolio.config;

import org.junit.jupiter.api.Test;

import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.*;

class SafeLogThrowableTest {

    @Test
    void redactsExceptionMessagesAndCausesButPreservesStackTrace() {
        String jdbcUrl = "jdbc:postgresql://db.example/prod?user=owner&password=secret";
        var cause = new IllegalStateException("connection failed: " + jdbcUrl);
        var original = new SQLException("could not connect to " + jdbcUrl, cause);
        var originalStack = original.getStackTrace();

        Throwable safe = SafeLogThrowable.redact(original);

        assertNotNull(safe);
        assertTrue(safe.toString().contains(SQLException.class.getName()));
        assertFalse(safe.toString().contains(jdbcUrl));
        assertFalse(safe.getMessage().contains(jdbcUrl));
        assertNull(safe.getCause());
        assertArrayEquals(originalStack, safe.getStackTrace());
    }

    @Test
    void handlesNullThrowable() {
        assertNull(SafeLogThrowable.redact(null));
    }
}
