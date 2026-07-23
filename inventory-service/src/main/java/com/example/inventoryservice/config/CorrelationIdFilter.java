package com.example.inventoryservice.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

/**
 * DISTRIBUTED TRACING — Correlation ID
 *
 * Correlation ID is a BUSINESS-LEVEL identifier set by the original caller.
 * It is different from traceId (set by Micrometer/Brave automatically).
 *
 * This filter:
 *   1. Reads X-Correlation-ID from the incoming request header
 *   2. Generates one if absent (this is the entry-point service)
 *   3. Stores it in MDC so it appears in every log line for this request
 *   4. Sets it on the response header so callers can correlate logs
 */
@Component
@Order(1)
public class CorrelationIdFilter extends OncePerRequestFilter {

    static final String CORRELATION_HEADER = "X-Correlation-ID";
    static final String MDC_KEY = "correlationId";

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String correlationId = request.getHeader(CORRELATION_HEADER);
        if (correlationId == null || correlationId.isBlank()) {
            correlationId = "COR-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        }

        MDC.put(MDC_KEY, correlationId);
        response.setHeader(CORRELATION_HEADER, correlationId);

        try {
            filterChain.doFilter(request, response);
        } finally {
            MDC.remove(MDC_KEY);
        }
    }
}
