package com.leisurebook.common;

import java.util.List;

/**
 * The JSON body of every error response (CLAUDE.md §9).
 */
public record ApiErrorResponse(
        String errorCode,
        String message,
        String traceId,
        List<Detail> details
) {

    // One wrong field, for example { "field": "date", "message": "must be a date like 2026-11-30" }
    public record Detail(String field, String message) {
    }
}
