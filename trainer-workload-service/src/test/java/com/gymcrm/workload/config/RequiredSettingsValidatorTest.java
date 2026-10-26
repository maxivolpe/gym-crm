package com.gymcrm.workload.config;

import org.junit.jupiter.api.DisplayName;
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

    private static MockEnvironment brokerEnvironment() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("spring.activemq.broker-url", "${BROKER_URL}")
                .withProperty("spring.activemq.user", "gymcrm")
                .withProperty("spring.activemq.password", "${BROKER_PASSWORD}");
        environment.setActiveProfiles("prod");
        return environment;
    }

    @Test
    @DisplayName("con las variables definidas no falla")
    void conTodasLasVariables_noFalla() {
        MockEnvironment environment = brokerEnvironment()
                .withProperty("BROKER_URL", "tcp://broker.internal:61616")
                .withProperty("BROKER_PASSWORD", "secreto-del-broker");

        assertDoesNotThrow(() -> validate(environment));
    }

    @Test
    @DisplayName("si faltan, corta el arranque nombrando cada variable y el perfil")
    void conVariablesFaltantes_nombraCadaUna() {
        IllegalStateException error = assertThrows(IllegalStateException.class, () -> validate(brokerEnvironment()));

        assertTrue(error.getMessage().contains("[prod]"));
        assertTrue(error.getMessage().contains("BROKER_URL"));
        assertTrue(error.getMessage().contains("BROKER_PASSWORD"));
        assertFalse(error.getMessage().contains("spring.activemq.user"));
    }

    @Test
    @DisplayName("el mensaje nunca incluye el valor de las variables que si estan definidas")
    void elMensajeNuncaIncluyeValores() {
        MockEnvironment environment = brokerEnvironment().withProperty("BROKER_PASSWORD", "secreto-del-broker");

        IllegalStateException error = assertThrows(IllegalStateException.class, () -> validate(environment));

        assertFalse(error.getMessage().contains("secreto-del-broker"));
        assertTrue(error.getMessage().contains("BROKER_URL"));
    }

    @Test
    @DisplayName("sin placeholders (valores literales) no falla")
    void sinPlaceholders_noFalla() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("spring.activemq.broker-url", "tcp://localhost:61616")
                .withProperty("spring.activemq.password", "literal");

        assertDoesNotThrow(() -> validate(environment));
    }

    @Test
    @DisplayName("sin MONGODB_URI corta el arranque nombrando la variable, nunca el valor de otras")
    void sinUriDeMongo_nombraLaVariable() {
        MockEnvironment environment = brokerEnvironment()
                .withProperty("BROKER_URL", "tcp://broker.internal:61616")
                .withProperty("BROKER_PASSWORD", "secreto-del-broker")
                .withProperty("spring.data.mongodb.uri", "${MONGODB_URI}");

        IllegalStateException error = assertThrows(IllegalStateException.class, () -> validate(environment));

        assertTrue(error.getMessage().contains("MONGODB_URI"));
        assertFalse(error.getMessage().contains("BROKER_URL"));
        assertFalse(error.getMessage().contains("secreto-del-broker"));
    }

    @Test
    @DisplayName("con MONGODB_URI definida no falla, y su valor (trae el password) nunca aparece en un mensaje")
    void conUriDeMongo_noFallaYNoFiltraElValor() {
        MockEnvironment defined = brokerEnvironment()
                .withProperty("BROKER_URL", "tcp://broker.internal:61616")
                .withProperty("BROKER_PASSWORD", "secreto-del-broker")
                .withProperty("spring.data.mongodb.uri", "${MONGODB_URI}")
                .withProperty("MONGODB_URI", "mongodb://app:password-de-la-base@mongo:27017/db");
        assertDoesNotThrow(() -> validate(defined));

        MockEnvironment missingBroker = brokerEnvironment()
                .withProperty("spring.data.mongodb.uri", "${MONGODB_URI}")
                .withProperty("MONGODB_URI", "mongodb://app:password-de-la-base@mongo:27017/db");
        IllegalStateException error = assertThrows(IllegalStateException.class, () -> validate(missingBroker));
        assertFalse(error.getMessage().contains("password-de-la-base"));
    }

    @Test
    @DisplayName("con el consumo apagado igual se exige la URI de Mongo")
    void conElConsumoApagado_seExigeLaUriDeMongo() {
        MockEnvironment environment = brokerEnvironment()
                .withProperty("gymcrm.workload.messaging.enabled", "false")
                .withProperty("spring.data.mongodb.uri", "${MONGODB_URI}");

        IllegalStateException error = assertThrows(IllegalStateException.class, () -> validate(environment));

        assertTrue(error.getMessage().contains("MONGODB_URI"));
        assertFalse(error.getMessage().contains("BROKER"));
    }

    @Test
    @DisplayName("con el consumo apagado no se piden las credenciales del broker")
    void conElConsumoApagado_noSePideElBroker() {
        MockEnvironment environment = brokerEnvironment().withProperty("gymcrm.workload.messaging.enabled", "false");

        assertDoesNotThrow(() -> validate(environment));
    }
}
