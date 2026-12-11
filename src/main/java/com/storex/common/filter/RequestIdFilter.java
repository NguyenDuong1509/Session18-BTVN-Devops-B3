package com.storex.common.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

/**
 * Gan 1 requestId (TraceId) duy nhat cho moi request va dua vao MDC cua Logback,
 * de moi dong log trong cung request deu co chung requestId.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestIdFilter extends OncePerRequestFilter {

    public static final String MDC_KEY = "requestId";
    public static final String HEADER_NAME = "X-Request-Id";

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        // Neu client/gateway da gui X-Request-Id thi dung lai de trace xuyen suot nhieu service
        String requestId = request.getHeader(HEADER_NAME);
        if (!StringUtils.hasText(requestId)) {
            requestId = UUID.randomUUID().toString();
        }

        // DA SUA: dua requestId vao MDC context cua Logback
        MDC.put(MDC_KEY, requestId);
        // Tra requestId ve cho client de khi bao loi co the tim log tuong ung
        response.setHeader(HEADER_NAME, requestId);

        try {
            filterChain.doFilter(request, response);
        } finally {
            // BAT BUOC xoa: thread cua Tomcat duoc tai su dung, neu khong xoa
            // request sau se bi dinh requestId cua request truoc
            MDC.remove(MDC_KEY);
        }
    }
}
