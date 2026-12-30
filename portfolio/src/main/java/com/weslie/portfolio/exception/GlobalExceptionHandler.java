package com.weslie.portfolio.exception;

import com.weslie.portfolio.dto.api.ApiError;
import com.weslie.portfolio.dto.api.ValidationError;
import com.weslie.portfolio.config.RequestIdFilter;
import com.weslie.portfolio.config.SafeLogThrowable;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.TypeMismatchException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.Errors;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<Object> handleBusiness(ApiException ex, WebRequest request) {
        return respond(ex,
                ex.code().status(),
                ex.code().name(),
                ex.getMessage(),
                List.of(),
                new HttpHeaders(),
                request);
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ResponseEntity<Object> handleConflict(OptimisticLockingFailureException ex, WebRequest request) {
        return respond(
                ex,
                HttpStatus.CONFLICT,
                "CONFLICT",
                "The resource has changed. Refresh it and try again.",
                List.of(),
                new HttpHeaders(),
                request);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Object> handleIntegrity(DataIntegrityViolationException ex, WebRequest request) {
        if (ex.getMostSpecificCause() instanceof SQLException sql) {
            if ("23505".equals(sql.getSQLState()) || "23503".equals(sql.getSQLState())) {
                return respond(
                        ex,
                        HttpStatus.CONFLICT,
                        "CONFLICT",
                        "Duplicate value or conflicting resource reference",
                        List.of(),
                        new HttpHeaders(),
                        request);
            }
            if ("23514".equals(sql.getSQLState()))
            {
                return respond(
                        ex,
                        HttpStatus.BAD_REQUEST,
                        "BAD_REQUEST",
                        "Invalid resource values",
                        List.of(),
                        new HttpHeaders(),
                        request);
            }
        }
        return handleUnexpected(ex, request);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Object> handleUnexpected(Exception ex, WebRequest request) {
        return handleExceptionInternal(
                ex,
                null,
                new HttpHeaders(),
                HttpStatus.INTERNAL_SERVER_ERROR,
                request);
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex,
                                                             Object body, HttpHeaders headers,
                                                             HttpStatusCode status, WebRequest request) {

        // Do not expose internal exception messages, rejected values or stack traces.
        if (status.is5xxServerError()) {
            return respond(
                    ex,
                    status,
                    status.value() == 500 ? "INTERNAL_SERVER_ERROR" : statusCode(status),
                    status.value() == 500 ? "An unexpected error occurred" : "The service could not complete the request",
                    List.of(), headers, request);
        }

        if (ex instanceof MaxUploadSizeExceededException) {
            var code = ErrorCode.FILE_TOO_LARGE;
            return respond(ex, code.status(), code.name(), code.message(), List.of(), headers, request);
        }

        if (ex instanceof MethodArgumentNotValidException validation) {
            return respond(ex, status, "VALIDATION_FAILED", "Request validation failed",
                    bindingErrors(validation.getBindingResult()), headers, request);
        }

        if (ex instanceof HandlerMethodValidationException validation) {
            List<ValidationError> errors = new ArrayList<>();
            for (var result : validation.getParameterValidationResults()) {
                if (result instanceof ParameterErrors beanErrors) {
                    errors.addAll(bindingErrors(beanErrors));
                } else {
                    var parameter = result.getMethodParameter();
                    String name = parameter.getParameterName();
                    String field = name != null ? name : "arg" + parameter.getParameterIndex();
                    result.getResolvableErrors().forEach(error ->
                            errors.add(new ValidationError(field, safeMessage(error.getDefaultMessage()))));
                }
            }
            validation.getCrossParameterValidationResults().forEach(error ->
                    errors.add(
                            new ValidationError("_global",
                                    safeMessage(error.getDefaultMessage()))));
            return respond(
                    ex,
                    status,
                    "VALIDATION_FAILED",
                    "Request validation failed",
                    errors,
                    headers,
                    request);
        }

        if (ex instanceof HttpMessageNotReadableException) {
            return respond(
                    ex,
                    status,
                    "MALFORMED_JSON",
                    "Request body is missing or invalid",
                    List.of(),
                    headers,
                    request);
        }

        if (ex instanceof MissingServletRequestPartException missing) {
            return respond(
                    ex,
                    status,
                    "MISSING_PART",
                    "Required multipart field is missing",
                    List.of(
                            new ValidationError(
                                    missing.getRequestPartName(),
                                    "Required")),
                    headers,
                    request);
        }

        if (ex instanceof MissingServletRequestParameterException missing) {
            return respond(
                    ex,
                    status,
                    "MISSING_PARAMETER",
                    "Required request parameter is missing",
                    List.of(
                            new ValidationError(
                                    missing.getParameterName(),
                                    "Required")),
                    headers,
                    request);
        }

        if (ex instanceof TypeMismatchException mismatch) {

            String field = mismatch
                    .getPropertyName() != null ? mismatch.getPropertyName() : "_request";

            if (ex instanceof MethodArgumentTypeMismatchException parameter) {
                field = parameter.getName();
            }
            return respond(
                    ex,
                    status,
                    "TYPE_MISMATCH",
                    "Request parameter has an invalid type",
                    List.of(
                            new ValidationError(
                                    field,
                                    "Invalid value type")),
                    headers,
                    request);
        }

        return respond(
                ex,
                status,
                statusCode(status),
                clientMessage(status),
                List.of(),
                headers,
                request);
    }

    private static List<ValidationError> bindingErrors(Errors errors) {
        List<ValidationError> details = new ArrayList<>();

        errors.getFieldErrors()
                .forEach(error -> details.add(
                        new ValidationError(error.getField(),
                error.isBindingFailure() ? "Invalid value type" : safeMessage(error.getDefaultMessage()))));

        errors.getGlobalErrors()
                .forEach(error ->
                details.add(new ValidationError("_global", safeMessage(error.getDefaultMessage()))));

        return details;
    }

    private static String safeMessage(String message) {
        // Constraint messages must be authored for public display; never interpolate input values.
        return message == null || message.isBlank() ? "Invalid value" : message;
    }

    private static String statusCode(HttpStatusCode status) {
        HttpStatus known = HttpStatus.resolve(status.value());
        return known == null ? "HTTP_" + status.value() : known.name();
    }

    private static String clientMessage(HttpStatusCode status) {
        return switch (status.value()) {
            case 400 -> "Invalid request";
            case 401 -> "Authentication required";
            case 403 -> "Access denied";
            case 404 -> "Resource not found";
            case 405 -> "HTTP method not allowed";
            case 406 -> "Requested response format is not supported";
            case 409 -> "Resource conflicts with its current state";
            case 413 -> "Request is too large";
            case 415 -> "Unsupported media type";
            case 429 -> "Too many requests";
            default -> "Request could not be completed";
        };
    }

    private ResponseEntity<Object> respond(Exception ex,
                                           HttpStatusCode status,
                                           String code, String message,
                                           List<ValidationError> errors,
                                           HttpHeaders headers, WebRequest request) {

        Object current = request.getAttribute(
                RequestIdFilter.ATTRIBUTE, RequestAttributes.SCOPE_REQUEST);

        String requestId = current instanceof String id ? id : UUID.randomUUID().toString();

        request.setAttribute(
                RequestIdFilter.ATTRIBUTE, requestId, RequestAttributes.SCOPE_REQUEST);

        if (status.is5xxServerError()) {
            // Log correlation and exception type without leaking database details or request contents.
            log.error("Request failed: requestId={}, status={}, exception={}",
                    requestId, status.value(), ex.getClass().getName(), SafeLogThrowable.redact(ex));
        }

        HttpHeaders responseHeaders = new HttpHeaders();
        responseHeaders.putAll(headers);
        responseHeaders.set(RequestIdFilter.HEADER, requestId);
        responseHeaders.setContentType(MediaType.APPLICATION_JSON);

        return super.handleExceptionInternal(
                ex,
                new ApiError(
                        status.value(),
                        code,
                        message,
                        errors,
                        requestId),
                responseHeaders,
                status,
                request);
    }
}
