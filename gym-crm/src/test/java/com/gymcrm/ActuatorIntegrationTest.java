package com.gymcrm;

import com.gymcrm.actuator.metrics.MetricNames;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.search.Search;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Actuator de punta a punta sobre el contexto REAL (perfil local): los dos health indicators
 * propios en /actuator/health, el entorno en /actuator/info y las metricas propias en
 * /actuator/prometheus, disparadas por requests reales a la API.
 *
 * <p>{@code @AutoConfigureObservability}: por defecto los tests de Boot no crean los registros de
 * exportacion (Prometheus) y el endpoint no existiria. Base H2 propia ({@code actuatorit}). Como los
 * contadores son del contexto compartido por los tests de esta clase, se comparan deltas
 * (antes/despues), nunca valores absolutos: el orden de ejecucion no importa (FIRST).</p>
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:actuatorit;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@AutoConfigureObservability(tracing = false)
class ActuatorIntegrationTest {

    private static final MediaType JSON = MediaType.APPLICATION_JSON;
    // Usuarios sembrados por import.sql (perfil local).
    private static final String SEEDED_TRAINEE = "John.Doe";
    private static final String SEEDED_TRAINEE_PASSWORD = "aB3dE9fG1h";
    private static final String SEEDED_TRAINER = "Mike.Smith";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MeterRegistry meterRegistry;

    // ------------------------------------------------------------------ helpers

    private double count(Search search) {
        Counter counter = search.counter();
        return counter == null ? 0 : counter.count();
    }

    private double registrations(String type) {
        return count(meterRegistry.find(MetricNames.REGISTRATIONS)
                .tag(MetricNames.TAG_TYPE, type).tag("result", "success"));
    }

    private double logins(String result) {
        return count(meterRegistry.find(MetricNames.LOGINS).tag("result", result));
    }

    private long trainingCreations() {
        Timer timer = meterRegistry.find(MetricNames.TRAINING_CREATION).timer();
        return timer == null ? 0 : timer.count();
    }

    private double activeTrainees() {
        return meterRegistry.get(MetricNames.ACTIVE_USERS).tag(MetricNames.TAG_ROLE, MetricNames.TRAINEE)
                .gauge().value();
    }

    private void registerTrainee(String firstName) throws Exception {
        mockMvc.perform(post("/api/trainees").contentType(JSON)
                        .content("{\"firstName\":\"" + firstName + "\",\"lastName\":\"Metrics\"}"))
                .andExpect(status().isCreated());
    }

    private void login(String password, int expectedStatus) throws Exception {
        mockMvc.perform(post("/api/auth/login").contentType(JSON)
                        .content("{\"username\":\"" + SEEDED_TRAINEE + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().is(expectedStatus));
    }

    private String prometheusScrape() throws Exception {
        return mockMvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    /** Una linea de serie de Prometheus: nombre{...etiquetas...} valor, con la etiqueta indicada. */
    private static boolean hasSeries(String scrape, String metric, String label) {
        return scrape.lines().anyMatch(line -> line.startsWith(metric + "{") && line.contains(label));
    }

    // ------------------------------------------------------------------ health / info

    @Test
    void health_estaUpEIncluyeLosDosIndicadoresPropiosConSusDetalles() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components.trainingTypeCatalog.status").value("UP"))
                .andExpect(jsonPath("$.components.trainingTypeCatalog.details.trainingTypes").value(6))
                .andExpect(jsonPath("$.components.databaseLatency.status").value("UP"))
                .andExpect(jsonPath("$.components.databaseLatency.details.latencyMs").isNumber())
                .andExpect(jsonPath("$.components.databaseLatency.details.thresholdMs").value(500));
    }

    @Test
    void info_informaLaAppYElEntorno() throws Exception {
        mockMvc.perform(get("/actuator/info"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.app.name").value("Gym CRM"))
                .andExpect(jsonPath("$.app.environment").value("local"));
    }

    // ------------------------------------------------------------------ metricas propias

    @Test
    void registrarUnTrainee_incrementaElContadorDeAltasYElGaugeDeActivos() throws Exception {
        double altasAntes = registrations(MetricNames.TRAINEE);
        double activosAntes = activeTrainees();

        registerTrainee("Alta");

        assertEquals(altasAntes + 1, registrations(MetricNames.TRAINEE));
        // El gauge consulta la base en cada lectura: refleja el alta sin que nadie lo actualice.
        assertEquals(activosAntes + 1, activeTrainees());
    }

    @Test
    void login_cuentaExitososYFallidosPorSeparado() throws Exception {
        double exitososAntes = logins("success");
        double fallidosAntes = logins("failure");

        login(SEEDED_TRAINEE_PASSWORD, 200);
        login("incorrecto", 401);

        assertEquals(exitososAntes + 1, logins("success"));
        assertEquals(fallidosAntes + 1, logins("failure"));
    }

    @Test
    void login_conBodyInvalido_noCuentaComoIntento() throws Exception {
        double exitososAntes = logins("success");
        double fallidosAntes = logins("failure");

        mockMvc.perform(post("/api/auth/login").contentType(JSON).content("{\"username\":\"John.Doe\"}"))
                .andExpect(status().isBadRequest());

        assertEquals(exitososAntes, logins("success"));
        assertEquals(fallidosAntes, logins("failure"));
    }

    @Test
    void crearUnTraining_registraSuDuracionEnElTimer() throws Exception {
        long antes = trainingCreations();
        String loginBody = mockMvc.perform(post("/api/auth/login").contentType(JSON)
                        .content("{\"username\":\"" + SEEDED_TRAINEE + "\",\"password\":\"" + SEEDED_TRAINEE_PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String bearer = "Bearer " + JsonPath.read(loginBody, "$.token");

        mockMvc.perform(post("/api/trainings").header("Authorization", bearer).contentType(JSON)
                        .content("{\"traineeUsername\":\"" + SEEDED_TRAINEE + "\",\"trainerUsername\":\""
                                + SEEDED_TRAINER + "\",\"trainingName\":\"Metricas\","
                                + "\"trainingDate\":\"2026-10-01\",\"trainingDuration\":30}"))
                .andExpect(status().isOk());

        assertEquals(antes + 1, trainingCreations());
    }

    @Test
    void prometheus_exponeLasMetricasPropiasConLasEtiquetasDeAppYEntorno() throws Exception {
        registerTrainee("Scrape");
        login(SEEDED_TRAINEE_PASSWORD, 200);

        String scrape = prometheusScrape();

        assertTrue(hasSeries(scrape, "gymcrm_users_active", "role=\"trainee\""));
        assertTrue(hasSeries(scrape, "gymcrm_users_active", "role=\"trainer\""));
        assertTrue(hasSeries(scrape, "gymcrm_registrations_total", "type=\"trainee\""));
        assertTrue(hasSeries(scrape, "gymcrm_logins_total", "result=\"success\""));
        assertTrue(hasSeries(scrape, "gymcrm_users_active", "application=\"gym-crm\""));
        assertTrue(hasSeries(scrape, "gymcrm_users_active", "environment=\"local\""));
        assertTrue(scrape.contains("# HELP gymcrm_users_active " + MetricNames.ACTIVE_USERS_DESCRIPTION));
    }
}
