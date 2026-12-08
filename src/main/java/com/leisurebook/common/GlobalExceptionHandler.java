package com.leisurebook.common;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.List;

/**
 * Turns every exception thrown while handling a request into the error JSON from CLAUDE.md §9.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    // Our own expected errors, for example 404 NOT_FOUND for activity 999
    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ApiErrorResponse> handleApiException(ApiException ex) {
        return build(ex.getStatus(), ex.getErrorCode(), ex.getMessage(), List.of());
    }

    // @Valid on a request body found wrong fields (used from Step 2)
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> handleInvalidBody(MethodArgumentNotValidException ex) {
        List<ApiErrorResponse.Detail> details = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> new ApiErrorResponse.Detail(error.getField(), error.getDefaultMessage()))
                .toList();
        return build(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "The request has invalid fields.", details);
    }

    // @Min / @Max on a controller parameter failed, for example /me/orders?size=0
    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ApiErrorResponse> handleInvalidParameter(HandlerMethodValidationException ex) {
        List<ApiErrorResponse.Detail> details = ex.getParameterValidationResults().stream()
                .flatMap(result -> result.getResolvableErrors().stream()
                        .map(error -> new ApiErrorResponse.Detail(
                                result.getMethodParameter().getParameterName(), error.getDefaultMessage())))
                .toList();
        return build(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "The request has invalid fields.", details);
    }

    // A path or query value has the wrong type, for example /activities/abc or ?date=30-11-2026
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiErrorResponse> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        String expectedType = ex.getRequiredType() == null ? "value" : ex.getRequiredType().getSimpleName();
        var detail = new ApiErrorResponse.Detail(ex.getName(), "must be a valid " + expectedType);
        return build(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "The request has invalid fields.", List.of(detail));
    }

    // The request body is missing or is not valid JSON (used from Step 2)
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiErrorResponse> handleUnreadableBody(HttpMessageNotReadableException ex) {
        return build(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "The request body is missing or is not valid JSON.", List.of());
    }

    // Safety net: the database refused a change. slots_available_ck means a slot would go below 0 spots.
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiErrorResponse> handleDataIntegrity(DataIntegrityViolationException ex) {
        String cause = String.valueOf(ex.getMostSpecificCause().getMessage());
        if (cause.contains("slots_available_ck")) {
            return build(HttpStatus.CONFLICT, "SLOT_FULL", "Not enough free spots.", List.of());
        }
        log.error("Database constraint failed", ex);
        return build(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "Something went wrong. Please try again later.", List.of());
    }

    // Everything else
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> handleOther(Exception ex) {
        // Spring's own web errors carry their status: unknown URL → 404, wrong HTTP method → 405,
        // missing ?date → 400. They are client mistakes, not bugs, so no stack trace.
        if (ex instanceof ErrorResponse springError) {
            HttpStatus status = HttpStatus.valueOf(springError.getStatusCode().value());
            String errorCode = status == HttpStatus.BAD_REQUEST ? "VALIDATION_FAILED" : status.name();
            return build(status, errorCode, ex.getMessage(), List.of());
        }

        // A real bug: log the full stack trace, but never send it to the client
        log.error("Unexpected error", ex);
        return build(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "Something went wrong. Please try again later.", List.of());
    }

    private ResponseEntity<ApiErrorResponse> build(HttpStatus status, String errorCode, String message,
                                                   List<ApiErrorResponse.Detail> details) {
        String traceId = MDC.get(TraceIdFilter.MDC_KEY); // saved by TraceIdFilter at the start of the request
        return ResponseEntity.status(status).body(new ApiErrorResponse(errorCode, message, traceId, details));
    }
}
