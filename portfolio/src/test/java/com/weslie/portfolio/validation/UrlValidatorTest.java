package com.weslie.portfolio.validation;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class UrlValidatorTest {

    private final UrlValidator validator = new UrlValidator();
    private static ValidatorFactory factory;
    private static Validator beanValidator;

    @BeforeAll
    static void setUp() {
        factory = Validation.buildDefaultValidatorFactory();
        beanValidator = factory.getValidator();
    }

    @AfterAll
    static void tearDown() {
        if (factory != null) {
            factory.close();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "https://github.com/ItsWeslie/Portfolio",
            "https://example.com",
            "https://example.com/project?id=10",
            "https://example.com#about",
            "HTTPS://example.com"
    })
    void validUrls(String url) {
        assertTrue(validator.isValid(url, null));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "http://example.com",
            "ftp://example.com",
            "javascript:alert(1)",
            "invalid-url",
            "https://",
            "https://user:password@example.com",
            "https://example.com/my project",
            "",
            " "
    })
    void invalidUrls(String url) {
        assertFalse(validator.isValid(url, null));
    }

    @Test
    void nullUrl() {
        assertTrue(validator.isValid(null, null));
    }

    @Test
    void validRequest() {
        assertTrue(beanValidator.validate(new TestRequest("https://example.com")).isEmpty());
    }

    @Test
    void invalidRequest() {
        var errors = beanValidator.validate(new TestRequest("http://example.com"));

        assertEquals(1, errors.size());
        var error = errors.iterator().next();
        assertEquals("url", error.getPropertyPath().toString());
        assertEquals("Invalid HTTPS URL", error.getMessage());
    }

    @Test
    void optionalUrl() {
        assertTrue(beanValidator.validate(new TestRequest(null)).isEmpty());
    }

    @Test
    void requiredUrl() {
        var errors = beanValidator.validate(new RequiredRequest(null));

        assertEquals(1, errors.size());
        var error = errors.iterator().next();
        assertEquals("url", error.getPropertyPath().toString());
        assertEquals("URL is required", error.getMessage());
    }

    record TestRequest(@ValidUrl String url) {}

    record RequiredRequest(
            @NotBlank(message = "URL is required")
            @ValidUrl String url
    ) {}
}
