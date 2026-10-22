package com.gymcrm.workload.config;

import com.gymcrm.workload.messaging.WorkloadMessagingProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.config.ConfigDataEnvironmentPostProcessor;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.DefaultResourceLoader;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * "JMS configuration supports multiple environments, as facilitated by profiles" (Task_Messaging). Resuelve la
 * configuracion de cada perfil igual que Spring Boot al arrancar (application.properties +
 * application-{perfil}.properties + placeholders), pero sin levantar el contexto ni conectarse a ningun broker: asi
 * local, dev, stg y prod se verifican aunque no haya un ActiveMQ disponible.
 */
class ProfileConfigurationTest {

    /** Variables de entorno simuladas, como las que tendria un despliegue de stg o prod. */
    private static final Map<String, Object> DEPLOYMENT_ENV = Map.of(
            "BROKER_URL", "tcp://broker.internal:61616", "BROKER_PASSWORD", "desde-el-entorno",
            "SERVICE_JWT_SECRET", "secreto-de-servicio-de-prueba-con-mas-de-32-caracteres");

    /**
     * Entorno aislado: se quitan las variables y propiedades REALES de la maquina (FIRST: el resultado no depende de si
     * quien corre el test tiene, por ejemplo, un BROKER_PASSWORD definido).
     */
    private static ConfigurableEnvironment resolve(Map<String, Object> simulatedEnv, String... profiles) {
        StandardEnvironment environment = new StandardEnvironment();
        MutablePropertySources sources = environment.getPropertySources();
        sources.remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
        sources.remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
        // Los tests de Spring apagan el consumo (src/test/resources/config); aca se lo vuelve a encender, porque lo que
        // se verifica es la configuracion REAL de cada perfil. El mapa recibido puede volver a apagarlo.
        Map<String, Object> withConsumer = new HashMap<>();
        withConsumer.put("gymcrm.workload.messaging.enabled", "true");
        withConsumer.putAll(simulatedEnv);
        sources.addFirst(new MapPropertySource("simulatedEnv", withConsumer));
        ConfigDataEnvironmentPostProcessor.applyTo(environment, new DefaultResourceLoader(), null, profiles);
        return environment;
    }

    private static WorkloadMessagingProperties messaging(ConfigurableEnvironment environment) {
        return Binder.get(environment).bind("gymcrm.workload.messaging", WorkloadMessagingProperties.class).get();
    }

    /** Lo que corta el arranque real ante una variable faltante: {@link RequiredSettingsValidator}. */
    private static String startupFailure(ConfigurableEnvironment environment) {
        return assertThrows(IllegalStateException.class,
                () -> RequiredSettingsValidatorTest.validate(environment)).getMessage();
    }

    @Test
    void sinPerfilActivo_arrancaEnLocal() {
        ConfigurableEnvironment env = resolve(Map.of());

        assertArrayEquals(new String[] {"local"}, env.getDefaultProfiles());
    }

    @ParameterizedTest
    @ValueSource(strings = {"local", "dev", "stg", "prod"})
    void cadaPerfil_tomaLaDireccionDelBrokerDeLaVariableDeEntorno(String profile) {
        ConfigurableEnvironment env = resolve(DEPLOYMENT_ENV, profile);

        assertEquals("tcp://broker.internal:61616", env.getProperty("spring.activemq.broker-url"));
        assertEquals("gymcrm", env.getProperty("spring.activemq.user"));
        assertEquals("desde-el-entorno", env.getProperty("spring.activemq.password"));
    }

    @ParameterizedTest
    @CsvSource({"local, 2, 5", "dev, 2, 5", "stg, 3, 5", "prod, 5, 10"})
    void cadaPerfil_tieneSusConsumidoresYSuPrefetch(String profile, int consumers, int prefetch) {
        WorkloadMessagingProperties properties = messaging(resolve(DEPLOYMENT_ENV, profile));

        assertEquals(consumers, properties.consumers());
        assertEquals(prefetch, properties.prefetch());
    }

    @ParameterizedTest
    @CsvSource({
            "local, 3, 500, 10000",
            "dev,   2, 300, 10000",
            "stg,   3, 500, 10000",
            "prod,  5, 500, 30000"
    })
    void cadaPerfil_tieneSuPoliticaDeReintentos(String profile, int retries, long initialMillis, long maximumMillis) {
        WorkloadMessagingProperties.Redelivery redelivery = messaging(resolve(DEPLOYMENT_ENV, profile)).redelivery();

        assertEquals(retries, redelivery.maximumRedeliveries());
        assertEquals(Duration.ofMillis(initialMillis), redelivery.initialDelay());
        assertEquals(Duration.ofMillis(maximumMillis), redelivery.maximumDelay());
        assertEquals(2.0, redelivery.backOffMultiplier());
    }

    @ParameterizedTest
    @ValueSource(strings = {"local", "dev", "stg", "prod"})
    void lasColasSonLasMismasEnTodosLosPerfiles(String profile) {
        WorkloadMessagingProperties properties = messaging(resolve(DEPLOYMENT_ENV, profile));

        assertEquals("trainer-workload.updates", properties.queue());
        assertEquals("DLQ.trainer-workload.updates", properties.deadLetterQueue());
    }

    @ParameterizedTest
    @ValueSource(strings = {"local", "dev"})
    void localYDev_sinBROKER_URL_usanElBrokerDeLaMaquina(String profile) {
        ConfigurableEnvironment env = resolve(Map.of("BROKER_PASSWORD", "x", "SERVICE_JWT_SECRET", "y"), profile);

        assertEquals("tcp://localhost:61616", env.getProperty("spring.activemq.broker-url"));
        assertDoesNotThrow(() -> RequiredSettingsValidatorTest.validate(env));
    }

    @ParameterizedTest
    @ValueSource(strings = {"stg", "prod"})
    void stgYProd_exigenLaDireccionDelBrokerExplicita(String profile) {
        Map<String, Object> withoutUrl = new HashMap<>(DEPLOYMENT_ENV);
        withoutUrl.remove("BROKER_URL");

        // Sin valor por defecto: el servicio no arranca, en vez de consumir de un broker equivocado.
        assertTrue(startupFailure(resolve(withoutUrl, profile)).contains("BROKER_URL"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"local", "dev", "stg", "prod"})
    void elPasswordSaleSoloDeLaVariableDeEntorno_enTodosLosPerfiles(String profile) {
        Map<String, Object> withoutPassword = new HashMap<>(DEPLOYMENT_ENV);
        withoutPassword.remove("BROKER_PASSWORD");

        String failure = startupFailure(resolve(withoutPassword, profile));

        assertTrue(failure.contains("BROKER_PASSWORD"));
        assertTrue(failure.contains("[" + profile + "]"));
        assertFalse(failure.contains("desde-el-entorno"));
    }

    @Test
    void conElConsumoApagado_noSeExigeNadaDelBroker() {
        ConfigurableEnvironment env = resolve(Map.of("gymcrm.workload.messaging.enabled", "false"), "prod");

        assertDoesNotThrow(() -> RequiredSettingsValidatorTest.validate(env));
        assertEquals("false", env.getProperty("management.health.jms.enabled"));
    }

    @Test
    void elHealthDeJms_siguealInterruptorDelConsumo() {
        assertEquals("true", resolve(DEPLOYMENT_ENV, "local").getProperty("management.health.jms.enabled"));
    }
}
