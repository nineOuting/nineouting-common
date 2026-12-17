package com.nineouting.backend.common.web.log;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.nineouting.backend.common.web.error.BusinessException;
import com.nineouting.backend.common.web.error.CommonErrorCode;
import com.nineouting.backend.common.web.error.GlobalExceptionHandler;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

class RequestLogFilterTest {

    private final Logger logger = (Logger) LoggerFactory.getLogger(RequestLogFilter.LOGGER_NAME);
    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();

    @BeforeEach
    void setUp() {
        appender.start();
        logger.addAppender(appender);
        logger.setLevel(Level.DEBUG);
    }

    @AfterEach
    void tearDown() {
        logger.detachAppender(appender);
        logger.setLevel(null);
    }

    private MockMvc mvc(Duration slowThreshold) {
        return MockMvcBuilders.standaloneSetup(new TestController())
                .setControllerAdvice(new GlobalExceptionHandler())
                .addFilters(new RequestLogFilter(slowThreshold))
                .build();
    }

    @Test
    void 정상이면서_빠른_요청은_DEBUG로_남긴다() throws Exception {
        mvc(Duration.ofSeconds(1)).perform(get("/items/7"));

        assertThat(appender.list).singleElement().satisfies(event -> {
            assertThat(event.getLevel()).isEqualTo(Level.DEBUG);
            assertThat(keyValues(event)).contains("method=GET", "route=/items/{id}", "status=200");
        });
    }

    @Test
    void 거절된_요청은_INFO로_남긴다() throws Exception {
        mvc(Duration.ofSeconds(1)).perform(get("/conflict"));

        assertThat(appender.list).singleElement().satisfies(event -> {
            assertThat(event.getLevel()).isEqualTo(Level.INFO);
            assertThat(keyValues(event)).contains("status=409");
        });
    }

    @Test
    void 서버_오류로_끝난_요청은_WARN으로_남긴다() throws Exception {
        mvc(Duration.ofSeconds(1)).perform(get("/boom"));

        assertThat(appender.list).singleElement().satisfies(event -> {
            assertThat(event.getLevel()).isEqualTo(Level.WARN);
            assertThat(event.getFormattedMessage()).isEqualTo("서버 오류로 끝난 요청");
            assertThat(keyValues(event)).contains("status=500");
        });
    }

    @Test
    void 기준보다_오래_걸린_정상_요청은_WARN으로_남긴다() throws Exception {
        mvc(Duration.ZERO).perform(get("/items/7"));

        assertThat(appender.list).singleElement().satisfies(event -> {
            assertThat(event.getLevel()).isEqualTo(Level.WARN);
            assertThat(event.getFormattedMessage()).isEqualTo("느린 요청");
        });
    }

    @Test
    void 경로_패턴이_있으면_path는_남기지_않는다() throws Exception {
        mvc(Duration.ofSeconds(1)).perform(get("/items/7"));

        assertThat(keyValues(appender.list.getFirst())).noneMatch(pair -> pair.startsWith("path="));
    }

    @Test
    void 경로_패턴을_모르면_실제_경로를_남기고_긴_조각은_가린다() throws Exception {
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new TestController())
                .addFilters(new RequestLogFilter(Duration.ofSeconds(1)), (request, response, chain) ->
                        ((HttpServletResponse) response).sendError(401))
                .build();

        mvc.perform(get("/api/invites/AbCdEf0123456789xyz/join?ref=mail"));

        assertThat(appender.list).singleElement().satisfies(event -> {
            assertThat(event.getLevel()).isEqualTo(Level.INFO);
            assertThat(keyValues(event)).contains("route=unmatched", "path=/api/invites/***/join", "status=401");
        });
    }

    @Test
    void 짧은_경로_조각은_그대로_남긴다() throws Exception {
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new TestController())
                .addFilters(new RequestLogFilter(Duration.ofSeconds(1)), (request, response, chain) ->
                        ((HttpServletResponse) response).sendError(401))
                .build();

        mvc.perform(get("/api/meetings/12/minutes"));

        assertThat(keyValues(appender.list.getFirst())).contains("path=/api/meetings/12/minutes");
    }

    @Test
    void actuator_요청은_남기지_않는다() throws Exception {
        mvc(Duration.ZERO).perform(get("/actuator/health"));

        assertThat(appender.list).isEmpty();
    }

    @Test
    void SSE처럼_비동기로_열린_요청은_남기지_않는다() throws Exception {
        mvc(Duration.ZERO).perform(get("/stream")).andExpect(request().asyncStarted());

        assertThat(appender.list).isEmpty();
    }

    @Test
    void INFO_레벨에서는_정상_요청이_남지_않는다() throws Exception {
        logger.setLevel(Level.INFO);

        mvc(Duration.ofSeconds(1)).perform(get("/items/7"));

        assertThat(appender.list).isEmpty();
    }

    private static List<String> keyValues(ILoggingEvent event) {
        return event.getKeyValuePairs().stream().map(pair -> pair.key + "=" + pair.value).toList();
    }

    @RestController
    static class TestController {

        @GetMapping("/items/{id}")
        String item(@PathVariable Long id) {
            return "ok";
        }

        @GetMapping("/conflict")
        String conflict() {
            throw new BusinessException(CommonErrorCode.CONFLICT);
        }

        @GetMapping("/boom")
        String boom() {
            throw new IllegalStateException("boom");
        }

        @GetMapping("/actuator/health")
        String health() {
            return "UP";
        }

        @GetMapping("/stream")
        SseEmitter stream() {
            return new SseEmitter(60_000L);
        }
    }
}
