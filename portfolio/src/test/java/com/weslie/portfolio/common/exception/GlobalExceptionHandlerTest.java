package com.weslie.portfolio.common.exception;

import com.weslie.portfolio.dto.ApiResponse;
import com.weslie.portfolio.config.RequestIdFilter;
import com.weslie.portfolio.exception.ApiException;
import com.weslie.portfolio.exception.ErrorCode;
import com.weslie.portfolio.exception.GlobalExceptionHandler;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class GlobalExceptionHandlerTest {

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new FixtureController())
                .setControllerAdvice(new GlobalExceptionHandler())
                .addFilters(new RequestIdFilter())
                .build();
    }

    @Test
    void successEnvelope() throws Exception {
        mvc.perform(get("/fixture"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("OK"))
                .andExpect(jsonPath("$.data").value("ready"))
                .andExpect(header().exists(RequestIdFilter.HEADER));
    }

    @Test
    void businessFailure() throws Exception {
        mvc.perform(get("/fixture/missing"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.code").value("NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("Project not found"))
                .andExpect(jsonPath("$.fieldErrors").isEmpty());
    }

    @Test
    void invalidBody() throws Exception {
        mvc.perform(post("/fixture").contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("title"))
                .andExpect(jsonPath("$.fieldErrors[0].message").value("Title is required"));
    }

    @Test
    void invalidParameter() throws Exception {
        mvc.perform(get("/fixture/limit").param("limit", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[0].message").value("Limit must be at least one"));
    }

    @Test
    void malformedJson() throws Exception {
        mvc.perform(post("/fixture").contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_JSON"));
    }

    @Test
    void missingParameter() throws Exception {
        mvc.perform(get("/fixture/limit"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MISSING_PARAMETER"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("limit"));
    }

    @Test
    void wrongParameterType() throws Exception {
        mvc.perform(get("/fixture/limit").param("limit", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("TYPE_MISMATCH"));
    }

    @Test
    void methodNotAllowedPreservesHeaders() throws Exception {
        mvc.perform(put("/fixture"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("Allow", containsString("GET")))
                .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));
    }

    @Test
    void unsupportedMediaType() throws Exception {
        mvc.perform(post("/fixture").contentType(MediaType.TEXT_PLAIN).content("hello"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_MEDIA_TYPE"));
    }

    @Test
    void concurrentUpdateIsConflict() throws Exception {
        mvc.perform(get("/fixture/conflict"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));
    }

    @Test
    void unexpectedErrorIsSafeAndCorrelated() throws Exception {
        MvcResult result = mvc.perform(get("/fixture/failure").header(RequestIdFilter.HEADER, "untrusted"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.code").value("INTERNAL_SERVER_ERROR"))
                .andExpect(jsonPath("$.message").value("An unexpected error occurred"))
                .andExpect(content().string(not(containsString("secret-db-detail"))))
                .andReturn();

        String id = result.getResponse().getHeader(RequestIdFilter.HEADER);
        assertNotNull(id);
        assertDoesNotThrow(() -> UUID.fromString(id));
        assertNotEquals("untrusted", id);
        assertTrue(result.getResponse().getContentAsString().contains(id));
    }

    @RestController
    static class FixtureController {

        @GetMapping("/fixture")
        ApiResponse<String> success() {
            return ApiResponse.of("OK", "ready");
        }

        @GetMapping("/fixture/missing")
        void missing() {
            throw new ApiException(ErrorCode.NOT_FOUND, "Project not found");
        }

        @PostMapping(value = "/fixture", consumes = MediaType.APPLICATION_JSON_VALUE)
        void create(@Valid @RequestBody Input input) {}

        @GetMapping("/fixture/limit")
        void limit(@RequestParam("limit") @Min(value = 1, message = "Limit must be at least one") int limit) {}

        @GetMapping("/fixture/conflict")
        void conflict() {
            throw new OptimisticLockingFailureException("internal detail");
        }

        @GetMapping("/fixture/failure")
        void failure() {
            throw new IllegalStateException("secret-db-detail");
        }
    }

    record Input(@NotBlank(message = "Title is required") String title) {}
}
