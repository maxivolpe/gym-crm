package com.gymcrm.config;

import org.junit.jupiter.api.Test;
import org.springframework.core.env.Environment;
import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RequiredSettingsValidatorTest {

    /** Lo mismo que hace Spring al arrancar: inyecta el Environment y ejecuta el post-procesador. */
    static void validate(Environment environment) {
        RequiredSettingsValidator validator = new RequiredSettingsValidator();
        validator.setEnvironment(environment);
        validator.postProcessBeanFactory(null);
    }

    private static MockEnvironment postgresEnvironment() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("spring.datasource.url", "jdbc:postgresql://${DB_HOST}:5432/gymcrm_prod")
                .withProperty("spring.datasource.username", "${DB_USERNAME}")
                .withProperty("spring.datasource.password", "${DB_PASSWORD}");
        environment.setActiveProfiles("prod");
        return environment;
    }

    @Test
    void conTodasLasVariablesDefinidas_noFalla() {
        MockEnvironment environment = postgresEnvironment()
                .withProperty("DB_HOST", "db.internal")
                .withProperty("DB_USERNAME", "gymcrm_prod")
                .withProperty("DB_PASSWORD", "secreto-de-prueba");

        assertDoesNotThrow(() -> validate(environment));
    }

    @Test
    void conVariablesFaltantes_fallaNombrandoCadaUnaYElPerfil() {
        MockEnvironment environment = postgresEnvironment().withProperty("DB_USERNAME", "gymcrm_prod");

        IllegalStateException error = assertThrows(IllegalStateException.class, () -> validate(environment));

        assertTrue(error.getMessage().contains("[prod]"));
        assertTrue(error.getMessage().contains("DB_HOST"));
        assertTrue(error.getMessage().contains("DB_PASSWORD"));
        assertFalse(error.getMessage().contains("spring.datasource.username"));
    }

    @Test
    void elMensajeNuncaIncluyeValoresDeLasVariablesQueSiEstanDefinidas() {
        MockEnvironment environment = postgresEnvironment().withProperty("DB_PASSWORD", "secreto-de-prueba");

        IllegalStateException error = assertThrows(IllegalStateException.class, () -> validate(environment));

        assertFalse(error.getMessage().contains("secreto-de-prueba"));
    }

    @Test
    void sinPlaceholders_comoEnLocalConH2_noFalla() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("spring.datasource.url", "jdbc:h2:mem:gymcrm")
                .withProperty("spring.datasource.username", "sa")
                .withProperty("spring.datasource.password", "");

        assertDoesNotThrow(() -> validate(environment));
    }

    private static MockEnvironment messagingEnvironment() {
        return new MockEnvironment()
                .withProperty("spring.activemq.broker-url", "${BROKER_URL}")
                .withProperty("spring.activemq.user", "gymcrm")
                .withProperty("spring.activemq.password", "${BROKER_PASSWORD}");
    }

    @Test
    void conLaMensajeriaHabilitada_faltarElBrokerCortaElArranqueNombrandoLasVariables() {
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> validate(messagingEnvironment()));

        assertTrue(error.getMessage().contains("BROKER_URL"));
        assertTrue(error.getMessage().contains("BROKER_PASSWORD"));
    }

    @Test
    void conLaMensajeriaHabilitada_conLasVariablesDefinidas_noFalla() {
        MockEnvironment environment = messagingEnvironment()
                .withProperty("BROKER_URL", "tcp://broker.internal:61616")
                .withProperty("BROKER_PASSWORD", "secreto-del-broker");

        assertDoesNotThrow(() -> validate(environment));
    }

    @Test
    void conLaMensajeriaApagada_noSePidenLasCredencialesDelBroker() {
        MockEnvironment environment = messagingEnvironment()
                .withProperty("gymcrm.integration.workload.enabled", "false");

        assertDoesNotThrow(() -> validate(environment));
    }

    @Test
    void elMensajeNuncaIncluyeElPasswordDelBroker() {
        MockEnvironment environment = messagingEnvironment().withProperty("BROKER_PASSWORD", "secreto-del-broker");

        IllegalStateException error = assertThrows(IllegalStateException.class, () -> validate(environment));

        assertFalse(error.getMessage().contains("secreto-del-broker"));
        assertTrue(error.getMessage().contains("BROKER_URL"));
    }
}
