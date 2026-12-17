package com.nineouting.backend.common.web.config;

import com.nineouting.backend.common.web.error.GlobalExceptionHandler;
import com.nineouting.backend.common.web.log.RequestLogFilter;
import com.nineouting.backend.common.web.log.RequestLogProperties;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.Ordered;

/**
 * 서비스가 web-common 의존성만 추가하면 전역 예외 처리와 요청 로그가 켜지게 한다.
 * 서비스의 기본 패키지 밖이라 컴포넌트 스캔에 잡히지 않기 때문에 자동 설정으로 등록한다.
 */
@AutoConfiguration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@Import(GlobalExceptionHandler.class)
@EnableConfigurationProperties(RequestLogProperties.class)
public class WebCommonAutoConfiguration {

    @Bean
    @ConditionalOnProperty(prefix = "nineouting.web.request-log", name = "enabled", matchIfMissing = true)
    FilterRegistrationBean<RequestLogFilter> requestLogFilter(RequestLogProperties properties) {
        var registration = new FilterRegistrationBean<>(new RequestLogFilter(properties.slowThreshold()));
        // 추적 필터(ServerHttpObservationFilter, HIGHEST_PRECEDENCE + 1) 안쪽에서 돌아야 MDC에 traceId가 있다
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 2);
        return registration;
    }
}
