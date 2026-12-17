package com.nineouting.backend.common.web.log;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 요청 로그 설정.
 *
 * @param enabled       요청 로그 필터를 켤지. 기본 켬
 * @param slowThreshold 이 시간 이상 걸린 요청은 정상 응답이어도 WARN으로 남긴다. 기본 1초
 */
@ConfigurationProperties(prefix = "nineouting.web.request-log")
public record RequestLogProperties(Boolean enabled, Duration slowThreshold) {

    public RequestLogProperties {
        enabled = enabled == null ? Boolean.TRUE : enabled;
        slowThreshold = slowThreshold == null ? Duration.ofSeconds(1) : slowThreshold;
    }
}
