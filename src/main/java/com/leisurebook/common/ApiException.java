package com.leisurebook.common;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/**
 * The exception our services throw for an expected error.
 * GlobalExceptionHandler turns it into the error JSON from CLAUDE.md §9.
 */
@Getter
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String errorCode;

    public ApiException(HttpStatus status, String errorCode, String message) {
        super(message);
        this.status = status;
        this.errorCode = errorCode;
    }
}
