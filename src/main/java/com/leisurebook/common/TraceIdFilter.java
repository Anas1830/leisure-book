package com.leisurebook.common;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Gives every request a traceId. It is saved in the MDC, so every log line of the request prints it,
 * and it is sent back in the X-Trace-Id response header.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE) // run before every other filter, so their log lines also have the traceId
public class TraceIdFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(TraceIdFilter.class);

    public static final String HEADER = "X-Trace-Id";
    public static final String MDC_KEY = "traceId";

    // A traceId sent by the client is reused only if it is short and has only letters, digits and '-'.
    // Anything else (for example a line break) could write fake lines into our log.
    private static final Pattern SAFE_ID = Pattern.compile("[A-Za-z0-9-]{1,64}");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String traceId = request.getHeader(HEADER);
        if (traceId == null || !SAFE_ID.matcher(traceId).matches()) {
            traceId = newTraceId();
        }

        MDC.put(MDC_KEY, traceId);
        response.setHeader(HEADER, traceId); // set now: after the body is written, headers can no longer change
        long start = System.nanoTime();
        try {
            chain.doFilter(request, response); // the rest of the request: controller → service → error handler
        } finally {
            // One line per request, so every traceId (also from a 200) can be found in the log.
            // Written before MDC.remove, so this line still has the traceId.
            long ms = (System.nanoTime() - start) / 1_000_000;
            log.info("{} {} -> {} ({} ms)", request.getMethod(), request.getRequestURI(), response.getStatus(), ms);
            MDC.remove(MDC_KEY); // the thread is reused for the next request
        }
    }

    // 16 hex characters, for example "b7e3c1a9f2d84e10"
    private static String newTraceId() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 16);
    }
}
