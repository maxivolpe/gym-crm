package com.gymcrm.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.config.ConfigDataEnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.DefaultResourceLoader;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Punto 3 / Nota 2 ("each environment - different db properties"). Resuelve la configuracion de
 * cada perfil igual que Spring Boot al arrancar (application.properties +
 * application-{perfil}.properties + placeholders ${...}), pero sin levantar el contexto ni
 * conectarse a una base: asi dev, stg y prod se verifican aunque no haya un PostgreSQL disponible.
 */
class ProfileConfigurationTest {

    /** Variables de entorno simuladas, como las que tendria un despliegue de stg o prod. */
    private static final Map<String, Object> DEPLOYMENT_ENV = Map.of(
            "DB_HOST", "db.internal", "DB_USERNAME", "gymcrm_app", "DB_PASSWORD", "desde-el-entorno",
            "JWT_SECRET", "secreto-jwt-de-prueba-con-mas-de-32-caracteres");

    /**
     * Entorno aislado: se quitan las variables y propiedades REALES de la maquina (FIRST: el
     * resultado no depende de si quien corre el test tiene, por ejemplo, un DB_PASSWORD definido).
     */
    private static ConfigurableEnvironment resolve(Map<String, Object> simulatedEnv, String... profiles) {
        StandardEnvironment environment = new StandardEnvironment();
        MutablePropertySources sources = environment.getPropertySources();
        sources.remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
        sources.remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
        sources.addFirst(new MapPropertySource("simulatedEnv", simulatedEnv));
        ConfigDataEnvironmentPostProcessor.applyTo(environment, new DefaultResourceLoader(), null, profiles);
        return environment;
    }

    @Test
    void sinPerfilActivo_arrancaEnLocalSobreH2EnMemoria() {
        ConfigurableEnvironment env = resolve(Map.of());

        assertArrayEquals(new String[] {"local"}, env.getDefaultProfiles());
        assertEquals("local", env.getProperty("gymcrm.environment"));
        assertTrue(env.getProperty("spring.datasource.url").startsWith("jdbc:h2:mem:"));
    }

    @ParameterizedTest
    @CsvSource({
            "local, jdbc:h2:mem:gymcrm;DB_CLOSE_DELAY=-1",
            "dev,   jdbc:postgresql://db.internal:5432/gymcrm_dev",
            "stg,   jdbc:postgresql://db.internal:5432/gymcrm_stg",
            "prod,  jdbc:postgresql://db.internal:5432/gymcrm_prod"
    })
    void cadaPerfil_apuntaASuPropiaBase(String profile, String expectedUrl) {
        ConfigurableEnvironment env = resolve(DEPLOYMENT_ENV, profile);

        assertEquals(expectedUrl, env.getProperty("spring.datasource.url"));
        assertEquals(profile, env.getProperty("gymcrm.environment"));
        assertEquals(profile, env.getProperty("management.metrics.tags.environment"));
    }

    @Test
    void dev_sinVariables_usaElPostgresDeLaMaquinaLocal() {
        ConfigurableEnvironment env = resolve(Map.of("DB_PASSWORD", "x", "JWT_SECRET", "y"), "dev");

        assertEquals("jdbc:postgresql://localhost:5432/gymcrm_dev", env.getProperty("spring.datasource.url"));
        assertEquals("gymcrm_dev", env.getProperty("spring.datasource.username"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"dev", "stg", "prod"})
    void postgres_elPasswordSaleSoloDeLaVariableDeEntorno(String profile) {
        ConfigurableEnvironment env = resolve(DEPLOYMENT_ENV, profile);
        assertEquals("desde-el-entorno", env.getProperty("spring.datasource.password"));

        ConfigurableEnvironment withoutPassword = resolve(Map.of("DB_HOST", "h", "DB_USERNAME", "u"), profile);
        // Sin DB_PASSWORD no hay valor por defecto: la app no arranca en vez de usar uno del repo.
        assertTrue(startupFailure(withoutPassword).contains("DB_PASSWORD"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"stg", "prod"})
    void stgYProd_exigenHostYUsuarioExplicitos(String profile) {
        String failure = startupFailure(resolve(Map.of("DB_PASSWORD", "x", "JWT_SECRET", "y"), profile));

        assertTrue(failure.contains("DB_HOST"));
        assertTrue(failure.contains("DB_USERNAME"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"dev", "stg", "prod"})
    void jwt_elSecretoSaleSoloDeLaVariableDeEntorno_yFaltarloCortaElArranque(String profile) {
        assertEquals("secreto-jwt-de-prueba-con-mas-de-32-caracteres",
                resolve(DEPLOYMENT_ENV, profile).getProperty("gymcrm.security.jwt.secret"));

        ConfigurableEnvironment withoutSecret = resolve(
                Map.of("DB_HOST", "h", "DB_USERNAME", "u", "DB_PASSWORD", "p"), profile);
        // Sin JWT_SECRET no hay valor por defecto: firmar con un secreto del repo permitiria falsificar tokens.
        assertTrue(startupFailure(withoutSecret).contains("JWT_SECRET"));
    }

    @Test
    void jwt_enLocal_elSecretoEsOpcional_yAusenteGeneraUnaClaveEfimera() {
        ConfigurableEnvironment local = resolve(Map.of(), "local");

        assertEquals("", local.getProperty("gymcrm.security.jwt.secret"));
        assertDoesNotThrow(() -> RequiredSettingsValidatorTest.validate(local));
    }

    @Test
    void seguridad_losValoresPorDefectoSonLosDelEnunciado() {
        ConfigurableEnvironment env = resolve(DEPLOYMENT_ENV, "prod");

        assertEquals("3", env.getProperty("gymcrm.security.login-attempts.max-failed-attempts"));
        assertEquals("5m", env.getProperty("gymcrm.security.login-attempts.lock-duration"));
        assertEquals("30m", env.getProperty("gymcrm.security.jwt.expiration"));
    }

    @ParameterizedTest
    @CsvSource({"stg", "prod"})
    void cors_enStgYProd_sinLaVariableNoSePermiteNingunOrigen(String profile) {
        assertEquals("", resolve(DEPLOYMENT_ENV, profile).getProperty("gymcrm.security.cors.allowed-origins"));

        Map<String, Object> withOrigins = new java.util.HashMap<>(DEPLOYMENT_ENV);
        withOrigins.put("CORS_ALLOWED_ORIGINS", "https://app.example.com");
        assertEquals("https://app.example.com",
                resolve(withOrigins, profile).getProperty("gymcrm.security.cors.allowed-origins"));
    }

    @ParameterizedTest
    @CsvSource({"local", "dev"})
    void cors_enLocalYDev_seDejanLosOrigenesDeUnFrontDeDesarrollo(String profile) {
        assertTrue(resolve(DEPLOYMENT_ENV, profile).getProperty("gymcrm.security.cors.allowed-origins")
                .contains("http://localhost:3000"));
    }

    @Test
    void dev_conSoloElPassword_arrancaSinErroresDeConfiguracion() {
        ConfigurableEnvironment env = resolve(Map.of("DB_PASSWORD", "x", "JWT_SECRET", "y"), "dev");

        assertDoesNotThrow(() -> RequiredSettingsValidatorTest.validate(env));
    }

    /** Lo que corta el arranque real ante una variable faltante: {@link RequiredSettingsValidator}. */
    private static String startupFailure(ConfigurableEnvironment env) {
        return assertThrows(IllegalStateException.class,
                () -> RequiredSettingsValidatorTest.validate(env)).getMessage();
    }

    @ParameterizedTest
    @CsvSource({
            "local, create-drop, ",
            "dev,   create-drop, ",
            "stg,   validate,    always",
            "prod,  validate,    always"
    })
    void estrategiaDeEsquema_recreaEnLocalYDevYValidaEnStgYProd(String profile, String ddlAuto, String sqlInit) {
        ConfigurableEnvironment env = resolve(DEPLOYMENT_ENV, profile);

        assertEquals(ddlAuto, env.getProperty("spring.jpa.hibernate.ddl-auto"));
        assertEquals(sqlInit, env.getProperty("spring.sql.init.mode"));
    }

    @Test
    void scriptsDeEsquemaDeStgYProd_existenEnElClasspath() {
        ConfigurableEnvironment env = resolve(DEPLOYMENT_ENV, "prod");

        assertTrue(new ClassPathResource(stripClasspath(env.getProperty("spring.sql.init.schema-locations"))).exists());
        assertTrue(new ClassPathResource(stripClasspath(env.getProperty("spring.sql.init.data-locations"))).exists());
    }

    @ParameterizedTest
    @CsvSource({"local, DEBUG", "dev, DEBUG", "stg, INFO", "prod, INFO"})
    void nivelDeLog_detalladoSoloFueraDeProduccion(String profile, String level) {
        assertEquals(level, resolve(DEPLOYMENT_ENV, profile).getProperty("logging.level.com.gymcrm"));
    }

    @Test
    void prod_exponeMenosEndpointsYOcultaLosDetallesDelHealth() {
        ConfigurableEnvironment prod = resolve(DEPLOYMENT_ENV, "prod");
        ConfigurableEnvironment local = resolve(DEPLOYMENT_ENV, "local");

        assertEquals("health,info,prometheus", prod.getProperty("management.endpoints.web.exposure.include"));
        assertEquals("never", prod.getProperty("management.endpoint.health.show-details"));
        assertEquals("health,info,metrics,prometheus", local.getProperty("management.endpoints.web.exposure.include"));
        assertEquals("always", local.getProperty("management.endpoint.health.show-details"));
    }

    private static String stripClasspath(String location) {
        return location.replace("classpath:", "");
    }
}
