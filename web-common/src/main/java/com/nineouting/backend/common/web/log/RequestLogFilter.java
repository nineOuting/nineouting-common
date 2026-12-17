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
 * 보안 필터에서 바로 거절된 요청처럼 경로 패턴을 모르면 실제 경로를 path로 남긴다.
 * 이때 토큰이나 티켓이 들어 있을 수 있는 긴 경로 조각({@value #MASK_MIN_LENGTH}자 이상)은 가린다.
 * traceId는 MDC에 있어 JSON 로그에 함께 나가므로, 추적(Tempo)과 이어서 볼 수 있다.
 */
public class RequestLogFilter extends OncePerRequestFilter {

    static final String LOGGER_NAME = "http.access";
    private static final Logger LOG = LoggerFactory.getLogger(LOGGER_NAME);
    static final int MASK_MIN_LENGTH = 16;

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
        var event = LOG.atLevel(level)
                .addKeyValue("method", request.getMethod())
                .addKeyValue("route", pattern == null ? "unmatched" : pattern.toString());
        if (pattern == null) {
            event = event.addKeyValue("path", maskedPath(request));
        }
        event.addKeyValue("status", status)
                .addKeyValue("durationMs", Math.round(elapsedNanos / 100_000.0) / 10.0)
                .log(message);
    }

    /** 쿼리 문자열 없는 실제 경로. 토큰, 티켓처럼 긴 조각은 *** 로 가린다 */
    static String maskedPath(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        String[] segments = path.split("/", -1);
        for (int i = 0; i < segments.length; i++) {
            if (segments[i].length() >= MASK_MIN_LENGTH) {
                segments[i] = "***";
            }
        }
        return String.join("/", segments);
    }
}
