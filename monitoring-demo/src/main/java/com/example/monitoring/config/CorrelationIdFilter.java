package com.example.monitoring.config;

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
 * TOPIC: DISTRIBUTED TRACING — Correlation ID
 *
 * Correlation ID is a BUSINESS-LEVEL identifier — different from traceId/spanId
 * which are set automatically by Micrometer/Brave.
 *
 * This filter runs on every request:
 *   1. Reads X-Correlation-ID from the incoming header
 *   2. Generates one (COR-XXXXXXXX) if the client didn't provide one
 *   3. Puts it in MDC → appears in every log line for this request
 *   4. Sets it on the response header so the caller can correlate logs
 *
 * The RestTemplateConfig interceptor then propagates it to downstream services.
 */
@Component
@Order(1)
public class CorrelationIdFilter extends OncePerRequestFilter {

    public static final String CORRELATION_HEADER = "X-Correlation-ID";
    public static final String MDC_KEY            = "correlationId";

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
