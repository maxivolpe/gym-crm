package com.gymcrm.workload.controller;

import com.gymcrm.workload.domain.ActionType;
import com.gymcrm.workload.dto.MonthlyWorkloadResponse;
import com.gymcrm.workload.dto.TrainerWorkloadResponse;
import com.gymcrm.workload.dto.TrainerWorkloadResponse.MonthWorkload;
import com.gymcrm.workload.dto.TrainerWorkloadResponse.YearWorkload;
import com.gymcrm.workload.dto.WorkloadUpdateRequest;
import com.gymcrm.workload.exception.TrainerWorkloadNotFoundException;
import com.gymcrm.workload.security.ProblemDetailWriter;
import com.gymcrm.workload.security.RestAccessDeniedHandler;
import com.gymcrm.workload.security.RestAuthenticationEntryPoint;
import com.gymcrm.workload.security.SecurityConfig;
import com.gymcrm.workload.security.ServiceJwtProperties;
import com.gymcrm.workload.service.TrainerWorkloadService;
import com.gymcrm.workload.support.TestTokens;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Solo la capa web (sin base de datos): que cada request llegue al servicio con los datos correctos y
 * que cada falla se traduzca al codigo HTTP que corresponde. El servicio es un mock; la seguridad es la REAL
 * (se importa SecurityConfig) y cada request manda un token valido, asi que tambien se verifica que el filtro
 * deje pasar al llamador autorizado. Las reglas de la seguridad en si estan en SecurityIntegrationTest.
 */
@WebMvcTest(TrainerWorkloadController.class)
@EnableConfigurationProperties(ServiceJwtProperties.class)
@Import({SecurityConfig.class, RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class,
        ProblemDetailWriter.class})
class TrainerWorkloadControllerTest {

    private static final String VALID_BODY = """
            {"trainerUsername":"John.Doe","trainerFirstName":"John","trainerLastName":"Doe",
             "isActive":true,"trainingDate":"2026-10-16","trainingDuration":60,"actionType":"ADD"}""";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TrainerWorkloadService service;

    @Autowired
    private ServiceJwtProperties properties;

    private TestTokens tokens;

    @BeforeEach
    void setUp() {
        tokens = TestTokens.from(properties);
    }

    @Test
    @DisplayName("POST con un aviso valido responde 200 y lo entrega al servicio")
    void post_avisoValido_responde200() throws Exception {
        mockMvc.perform(post("/api/trainer-workloads").with(tokens.asWriter()).contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isOk());

        verify(service).updateWorkload(new WorkloadUpdateRequest("John.Doe", "John", "Doe", true,
                LocalDate.of(2026, 10, 16), 60, ActionType.ADD));
    }

    @Test
    @DisplayName("POST sin campos responde 400 y detalla cada campo obligatorio")
    void post_cuerpoVacio_responde400ConElDetalle() throws Exception {
        mockMvc.perform(post("/api/trainer-workloads").with(tokens.asWriter()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.errors.trainerUsername").exists())
                .andExpect(jsonPath("$.errors.isActive").exists())
                .andExpect(jsonPath("$.errors.actionType").exists())
                .andExpect(jsonPath("$.errors.trainingDuration").exists());

        verify(service, never()).updateWorkload(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "esto no es json",
            "{\"trainerUsername\": ",
            "{\"trainerUsername\":\"John.Doe\",\"actionType\":\"REMOVE\"}",
            "{\"trainerUsername\":\"John.Doe\",\"trainingDate\":\"16/10/2026\"}"})
    @DisplayName("POST con JSON roto, accion desconocida o fecha mal formada responde 400, nunca 500")
    void post_cuerpoIlegible_responde400(String body) throws Exception {
        mockMvc.perform(post("/api/trainer-workloads").with(tokens.asWriter()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"));

        verify(service, never()).updateWorkload(any());
    }

    @Test
    @DisplayName("POST sin cuerpo responde 400 y con otro Content-Type responde 415")
    void post_sinCuerpoOContentTypeIncorrecto() throws Exception {
        mockMvc.perform(post("/api/trainer-workloads").with(tokens.asWriter()).contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/trainer-workloads").with(tokens.asWriter()).contentType(MediaType.TEXT_PLAIN).content(VALID_BODY))
                .andExpect(status().isUnsupportedMediaType());
    }

    @Test
    @DisplayName("GET del resumen devuelve los anios con sus meses")
    void get_resumen_devuelveLaEstructuraAnidada() throws Exception {
        when(service.getWorkload("John.Doe")).thenReturn(new TrainerWorkloadResponse("John.Doe", "John", "Doe",
                true, List.of(new YearWorkload(2026, List.of(new MonthWorkload(10, 120))))));

        mockMvc.perform(get("/api/trainer-workloads/John.Doe").with(tokens.asReader()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trainerUsername").value("John.Doe"))
                .andExpect(jsonPath("$.trainerStatus").value(true))
                .andExpect(jsonPath("$.years[0].year").value(2026))
                .andExpect(jsonPath("$.years[0].months[0].month").value(10))
                .andExpect(jsonPath("$.years[0].months[0].trainingSummaryDuration").value(120));
    }

    @Test
    @DisplayName("GET de las horas de un mes devuelve los minutos")
    void get_mes_devuelveLosMinutos() throws Exception {
        when(service.getMonthlyWorkload("John.Doe", 2026, 10))
                .thenReturn(new MonthlyWorkloadResponse("John.Doe", 2026, 10, 120));

        mockMvc.perform(get("/api/trainer-workloads/John.Doe/years/2026/months/10").with(tokens.asReader()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trainingSummaryDuration").value(120))
                .andExpect(jsonPath("$.month").value(10));
    }

    @Test
    @DisplayName("GET de un trainer sin avisos responde 404 con el detalle")
    void get_trainerDesconocido_responde404() throws Exception {
        when(service.getWorkload("Nadie.Existe")).thenThrow(new TrainerWorkloadNotFoundException("Nadie.Existe"));

        mockMvc.perform(get("/api/trainer-workloads/Nadie.Existe").with(tokens.asReader()))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.detail").value("No hay workload registrado para el trainer 'Nadie.Existe'"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/api/trainer-workloads/John.Doe/years/2026/months/13",
            "/api/trainer-workloads/John.Doe/years/2026/months/0",
            "/api/trainer-workloads/John.Doe/years/0/months/10",
            "/api/trainer-workloads/John.Doe/years/-5/months/10",
            "/api/trainer-workloads/John.Doe/years/abc/months/10",
            "/api/trainer-workloads/John.Doe/years/2026/months/octubre"})
    @DisplayName("GET con anio o mes invalido responde 400, nunca 500")
    void get_anioOMesInvalido_responde400(String url) throws Exception {
        mockMvc.perform(get(url).with(tokens.asReader()))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"));

        verify(service, never()).getMonthlyWorkload(any(), org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.anyInt());
    }

    @Test
    @DisplayName("un choque de datos responde 409 sin exponer el mensaje de la base")
    void post_choqueDeDatos_responde409() throws Exception {
        doThrow(new DataIntegrityViolationException("Unique index violation: PUBLIC.TRAINER_WORKLOADS"))
                .when(service).updateWorkload(any());

        mockMvc.perform(post("/api/trainer-workloads").with(tokens.asWriter()).contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(
                        "El aviso choco con otro simultaneo del mismo trainer; se puede reintentar"));
    }

    @Test
    @DisplayName("un bloqueo que no se obtiene a tiempo responde 503 con Retry-After")
    void post_bloqueoNoObtenido_responde503() throws Exception {
        doThrow(new CannotAcquireLockException("timeout")).when(service).updateWorkload(any());

        mockMvc.perform(post("/api/trainer-workloads").with(tokens.asWriter()).contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().string("Retry-After", "1"));
    }

    @Test
    @DisplayName("una base de datos que no responde (sin conexion, consulta vencida) responde 503 sin filtrar el mensaje")
    void post_baseNoDisponible_responde503() throws Exception {
        for (RuntimeException failure : List.of(
                new org.springframework.dao.DataAccessResourceFailureException("jdbc:h2:mem:workload secreto"),
                new org.springframework.transaction.CannotCreateTransactionException("secreto"),
                new org.springframework.dao.QueryTimeoutException("secreto"),
                new org.springframework.dao.TransientDataAccessResourceException("secreto"))) {
            doThrow(failure).when(service).updateWorkload(any());

            mockMvc.perform(post("/api/trainer-workloads").with(tokens.asWriter()).contentType(MediaType.APPLICATION_JSON)
                            .content(VALID_BODY))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(header().string("Retry-After", "1"))
                    .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("secreto"))));
        }
    }

    @Test
    @DisplayName("un error inesperado responde 500 generico, sin filtrar el mensaje de la excepcion")
    void post_errorInesperado_responde500Generico() throws Exception {
        doThrow(new IllegalStateException("detalle interno que no debe salir")).when(service).updateWorkload(any());

        mockMvc.perform(post("/api/trainer-workloads").with(tokens.asWriter()).contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.detail").value("Ocurrio un error inesperado"))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("detalle interno"))));
    }
}
