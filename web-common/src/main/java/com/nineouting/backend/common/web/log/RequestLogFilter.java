package com.nineouting.backend.common.web.log;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerMapping;

/**
 * 요청 한 건이 끝날 때 한 줄을 남긴다. 문제를 찾을 때 볼 요청만 기본 레벨(INFO)에 남도록 레벨을 나눈다.
 * <ul>
 *   <li>5xx, 처리 중 예외, 느린 요청: WARN</li>
 *   <li>4xx: INFO</li>
 *   <li>그 밖의 정상 요청: DEBUG (기본 설정에서는 남지 않는다)</li>
 * </ul>
 * actuator 요청과 SSE처럼 비동기로 오래 열려 있는 요청은 남기지 않는다.
 * traceId는 MDC에 있어 JSON 로그에 함께 나가므로, 추적(Tempo)과 이어서 볼 수 있다.
 */
public class RequestLogFilter extends OncePerRequestFilter {

    static final String LOGGER_NAME = "http.access";
    private static final Logger LOG = LoggerFactory.getLogger(LOGGER_NAME);

    private final long slowThresholdNanos;

    public RequestLogFilter(Duration slowThreshold) {
        this.slowThresholdNanos = slowThreshold.toNanos();
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return path.equals("/actuator") || path.startsWith("/actuator/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        long started = System.nanoTime();
        boolean failed = true;
        try {
            chain.doFilter(request, response);
            failed = false;
        } finally {
            if (!request.isAsyncStarted()) {
                log(request, failed ? 500 : response.getStatus(), failed, System.nanoTime() - started);
            }
        }
    }

    private void log(HttpServletRequest request, int status, boolean failed, long elapsedNanos) {
        boolean slow = elapsedNanos >= slowThresholdNanos;
        Level level;
        String message;
        if (failed || status >= 500) {
            level = Level.WARN;
            message = "서버 오류로 끝난 요청";
        } else if (slow) {
            level = Level.WARN;
            message = "느린 요청";
        } else if (status >= 400) {
            level = Level.INFO;
            message = "거절된 요청";
        } else {
            level = Level.DEBUG;
            message = "처리된 요청";
        }
        if (!LOG.isEnabledForLevel(level)) {
            return;
        }
        Object pattern = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        LOG.atLevel(level)
                .addKeyValue("method", request.getMethod())
                .addKeyValue("route", pattern == null ? "unmatched" : pattern.toString())
                .addKeyValue("status", status)
                .addKeyValue("durationMs", Math.round(elapsedNanos / 100_000.0) / 10.0)
                .log(message);
    }
}
