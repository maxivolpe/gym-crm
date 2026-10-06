package com.gymcrm.security;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.gymcrm.security.bruteforce.LoginAttemptProperties;
import com.gymcrm.security.jwt.JwtProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SecurityStartupLoggerTest {

    private Logger logger;
    private ListAppender<ILoggingEvent> appender;

    @BeforeEach
    void setUp() {
        logger = (Logger) LoggerFactory.getLogger(SecurityStartupLogger.class);
        appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
    }

    @AfterEach
    void tearDown() {
        logger.detachAppender(appender);
    }

    private SecurityStartupLogger loggerFor(List<String> origins) {
        return new SecurityStartupLogger(
                new JwtProperties("super-secreto-de-firma-123456789012", Duration.ofMinutes(30), "gym-crm"),
                new LoginAttemptProperties(3, Duration.ofMinutes(5)),
                new CorsProperties(origins, List.of("GET"), List.of("Authorization"), List.of(), Duration.ofHours(1)));
    }

    @Test
    void logSecurityPolicy_informaVigenciaBloqueoYOrigenes_sinElSecreto() {
        loggerFor(List.of("https://app.example.com")).logSecurityPolicy();

        assertEquals(1, appender.list.size());
        String line = appender.list.get(0).getFormattedMessage();
        assertTrue(line.contains("PT30M"));
        assertTrue(line.contains("3 login(s) fallidos -> PT5M"));
        assertTrue(line.contains("https://app.example.com"));
        assertFalse(line.contains("super-secreto"), "el secreto de firma nunca va al log");
    }

    @Test
    void logSecurityPolicy_sinOrigenesCors_loDiceExplicitamente() {
        loggerFor(List.of()).logSecurityPolicy();

        assertTrue(appender.list.get(0).getFormattedMessage().contains("CORS origenes=(ninguno)"));
    }
}
