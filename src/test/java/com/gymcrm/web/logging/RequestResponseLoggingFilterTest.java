package com.gymcrm.web.logging;

import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RequestResponseLoggingFilterTest {

    private final RequestResponseLoggingFilter filter = new RequestResponseLoggingFilter();
    private ch.qos.logback.classic.Logger logbackLogger;
    private ListAppender<ILoggingEvent> appender;

    @BeforeEach
    void setUp() {
        logbackLogger = (ch.qos.logback.classic.Logger) LoggerFactory.getLogger(RequestResponseLoggingFilter.class);
        appender = new ListAppender<>();
        appender.start();
        logbackLogger.addAppender(appender);
    }

    @AfterEach
    void tearDown() {
        logbackLogger.detachAppender(appender);
    }

    @Test
    void doFilterInternal_copiaElBodyBufferedAlResponseReal() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/trainees");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = (req, res) -> {
            res.getOutputStream().write("{\"username\":\"Ana.Lopez\",\"password\":\"gener4ted\"}"
                    .getBytes(StandardCharsets.UTF_8));
            ((HttpServletResponse) res).setStatus(201);
        };

        filter.doFilterInternal(request, response, chain);

        assertEquals(201, response.getStatus());
        assertEquals("{\"username\":\"Ana.Lopez\",\"password\":\"gener4ted\"}", response.getContentAsString());
    }

    @Test
    void doFilterInternal_noLoguearElPasswordEnTextoPlano() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("PUT", "/api/auth/password");
        request.setContent("{\"newPassword\":\"nuevaSecreta\"}".getBytes(StandardCharsets.UTF_8));
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = (req, res) -> {
            req.getInputStream().readAllBytes();
            res.getOutputStream().write("{}".getBytes(StandardCharsets.UTF_8));
        };

        filter.doFilterInternal(request, response, chain);

        String logged = appender.list.stream()
                .map(ILoggingEvent::getFormattedMessage)
                .reduce("", String::concat);
        assertFalse(logged.contains("nuevaSecreta"));
        assertTrue(logged.contains("***"));
    }

    @Test
    void shouldNotFilter_rutasDeSwaggerYOpenApiQuedanExcluidas() {
        assertTrue(filter.shouldNotFilter(new MockHttpServletRequest("GET", "/swagger-ui/index.html")));
        assertTrue(filter.shouldNotFilter(new MockHttpServletRequest("GET", "/v3/api-docs")));
        assertFalse(filter.shouldNotFilter(new MockHttpServletRequest("GET", "/api/trainees/Ana.Lopez")));
    }
}
