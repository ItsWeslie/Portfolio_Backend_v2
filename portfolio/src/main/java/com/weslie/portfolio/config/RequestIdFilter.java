package com.weslie.portfolio.config;

import java.io.IOException;
import java.util.UUID;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
@Slf4j
public class RequestIdFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-Request-Id";
    public static final String ATTRIBUTE = RequestIdFilter.class.getName() + ".id";
    public static final String MDC_KEY = "requestId";
    private static final String HEALTH_PATH = "/actuator/health";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        // Generate our own identifier; do not trust arbitrary incoming header values.
        String requestId = UUID.randomUUID().toString();
        String previousRequestId = MDC.get(MDC_KEY);
        request.setAttribute(ATTRIBUTE, requestId);
        response.setHeader(HEADER, requestId);
        MDC.put(MDC_KEY, requestId);

        long startedAt = System.nanoTime();
        boolean completed = false;
        String method = request.getMethod();
        String path = request.getRequestURI();

        try {
            chain.doFilter(request, response);
            completed = true;
        } catch (IOException | ServletException | RuntimeException ex) {
            long durationMs = elapsedMillis(startedAt);
            log.error("HTTP request processing aborted method={} path={} durationMs={} exception={}",
                    method, path, durationMs, ex.getClass().getName(), SafeLogThrowable.redact(ex));
            throw ex;
        } finally {
            if (completed) {
                int status = response.getStatus();
                long durationMs = elapsedMillis(startedAt);

                if (HEALTH_PATH.equals(path)) {
                    log.debug("HTTP request completed method={} path={} status={} durationMs={}",
                            method, path, status, durationMs);
                } else if (status >= HttpServletResponse.SC_INTERNAL_SERVER_ERROR) {
                    log.warn("HTTP request completed method={} path={} status={} durationMs={}",
                            method, path, status, durationMs);
                } else {
                    log.info("HTTP request completed method={} path={} status={} durationMs={}",
                            method, path, status, durationMs);
                }
            }

            // Never leak request context into a reused servlet-container thread.
            if (previousRequestId == null) {
                MDC.remove(MDC_KEY);
            } else {
                MDC.put(MDC_KEY, previousRequestId);
            }
        }
    }

    private static long elapsedMillis(long startedAt) {
        return (System.nanoTime() - startedAt) / 1_000_000L;
    }
}
