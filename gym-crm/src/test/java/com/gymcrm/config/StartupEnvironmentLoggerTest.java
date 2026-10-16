package com.gymcrm.config;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StartupEnvironmentLoggerTest {

    private Logger logger;
    private ListAppender<ILoggingEvent> appender;

    @BeforeEach
    void setUp() {
        logger = (Logger) LoggerFactory.getLogger(StartupEnvironmentLogger.class);
        appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
    }

    @AfterEach
    void tearDown() {
        logger.detachAppender(appender);
    }

    @Test
    void withoutParameters_quitaLosParametrosDeH2YDePostgres() {
        assertEquals("jdbc:h2:mem:gymcrm",
                StartupEnvironmentLogger.withoutParameters("jdbc:h2:mem:gymcrm;DB_CLOSE_DELAY=-1"));
        assertEquals("jdbc:postgresql://db:5432/gymcrm_prod",
                StartupEnvironmentLogger.withoutParameters("jdbc:postgresql://db:5432/gymcrm_prod?password=secreto"));
        assertEquals("jdbc:postgresql://db/gymcrm",
                StartupEnvironmentLogger.withoutParameters("jdbc:postgresql://db/gymcrm"));
        assertEquals("(no configurada)", StartupEnvironmentLogger.withoutParameters(null));
    }

    @Test
    void logEnvironment_informaEntornoPerfilYBaseSinCredenciales() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("gymcrm.environment", "prod")
                .withProperty("spring.datasource.url", "jdbc:postgresql://db:5432/gymcrm_prod?password=secreto");
        environment.setActiveProfiles("prod");

        new StartupEnvironmentLogger(environment).logEnvironment();

        String line = appender.list.get(0).getFormattedMessage();
        assertTrue(line.contains("entorno=prod"));
        assertTrue(line.contains("perfiles=[prod]"));
        assertTrue(line.contains("jdbc:postgresql://db:5432/gymcrm_prod"));
        assertFalse(line.contains("secreto"));
    }

    @Test
    void logEnvironment_sinPerfilActivo_informaElPerfilPorDefecto() {
        MockEnvironment environment = new MockEnvironment().withProperty("gymcrm.environment", "local");
        environment.setDefaultProfiles("local");

        new StartupEnvironmentLogger(environment).logEnvironment();

        assertTrue(appender.list.get(0).getFormattedMessage().contains("perfiles=[local]"));
    }
}
