package com.gymcrm.workload.controller;

import com.gymcrm.workload.dto.MonthlyWorkloadResponse;
import com.gymcrm.workload.dto.TrainerWorkloadResponse;
import com.gymcrm.workload.dto.TrainerWorkloadResponse.MonthWorkload;
import com.gymcrm.workload.dto.TrainerWorkloadResponse.YearWorkload;
import com.gymcrm.workload.exception.TrainerWorkloadNotFoundException;
import com.gymcrm.workload.security.ProblemDetailWriter;
import com.gymcrm.workload.security.RestAccessDeniedHandler;
import com.gymcrm.workload.security.RestAuthenticationEntryPoint;
import com.gymcrm.workload.security.SecurityConfig;
import com.gymcrm.workload.security.ServiceJwtProperties;
import com.gymcrm.workload.service.TrainerTrainingSummaryService;
import com.gymcrm.workload.support.TestTokens;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Solo la capa web (sin base de datos): que cada consulta llegue al servicio con los datos correctos y que cada falla se
 * traduzca al codigo HTTP que corresponde. El servicio es un mock; la seguridad es la REAL (se importa SecurityConfig) y
 * cada request manda un token valido, asi que tambien se verifica que el filtro deje pasar al llamador autorizado. Las
 * reglas de la seguridad en si estan en SecurityIntegrationTest.
 */
@WebMvcTest(TrainerWorkloadController.class)
@EnableConfigurationProperties(ServiceJwtProperties.class)
@Import({SecurityConfig.class, RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class,
        ProblemDetailWriter.class})
class TrainerWorkloadControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TrainerTrainingSummaryService service;

    @Autowired
    private ServiceJwtProperties properties;

    private TestTokens tokens;

    @BeforeEach
    void setUp() {
        tokens = TestTokens.from(properties);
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
    @DisplayName("GET de la busqueda por nombre y apellido devuelve la lista de resumenes que coinciden")
    void get_busquedaPorNombre_devuelveLaLista() throws Exception {
        when(service.findByName("John", "Doe")).thenReturn(List.of(
                new TrainerWorkloadResponse("John.Doe", "John", "Doe", true,
                        List.of(new YearWorkload(2026, List.of(new MonthWorkload(10, 120))))),
                new TrainerWorkloadResponse("John.Doe2", "John", "Doe", false, List.of())));

        mockMvc.perform(get("/api/trainer-workloads").param("firstName", "John").param("lastName", "Doe")
                        .with(tokens.asReader()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].trainerUsername").value("John.Doe"))
                .andExpect(jsonPath("$[0].years[0].months[0].trainingSummaryDuration").value(120))
                .andExpect(jsonPath("$[1].trainerStatus").value(false));
    }

    @Test
    @DisplayName("GET de la busqueda sin coincidencias responde 200 con una lista vacia")
    void get_busquedaSinCoincidencias_listaVacia() throws Exception {
        when(service.findByName("Nadie", "Nada")).thenReturn(List.of());

        mockMvc.perform(get("/api/trainer-workloads").param("firstName", "Nadie").param("lastName", "Nada")
                        .with(tokens.asReader()))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "?firstName=John", "?lastName=Doe", "?firstName=&lastName=Doe",
            "?firstName=John&lastName="})
    @DisplayName("GET de la busqueda sin nombre o sin apellido (o vacios) responde 400, y no llega al servicio")
    void get_busquedaIncompleta_responde400(String query) throws Exception {
        mockMvc.perform(get("/api/trainer-workloads" + query).with(tokens.asReader()))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"));

        verify(service, never()).findByName(any(), any());
    }

    @Test
    @DisplayName("GET de la busqueda con nombre o apellido en blanco (solo espacios) responde 400")
    void get_busquedaEnBlanco_responde400() throws Exception {
        mockMvc.perform(get("/api/trainer-workloads").param("firstName", "   ").param("lastName", "Doe")
                        .with(tokens.asReader()))
                .andExpect(status().isBadRequest());

        verify(service, never()).findByName(any(), any());
    }

    @Test
    @DisplayName("GET de la busqueda con un nombre de mas de 255 caracteres responde 400")
    void get_busquedaConTextoDemasiadoLargo_responde400() throws Exception {
        mockMvc.perform(get("/api/trainer-workloads").param("firstName", "J".repeat(256)).param("lastName", "Doe")
                        .with(tokens.asReader()))
                .andExpect(status().isBadRequest());

        verify(service, never()).findByName(any(), any());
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
            "/api/trainer-workloads/John.Doe/years/1000000000/months/10",
            "/api/trainer-workloads/John.Doe/years/abc/months/10",
            "/api/trainer-workloads/John.Doe/years/2026/months/octubre"})
    @DisplayName("GET con anio o mes invalido responde 400, nunca 500")
    void get_anioOMesInvalido_responde400(String url) throws Exception {
        mockMvc.perform(get(url).with(tokens.asReader()))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"));

        verify(service, never()).getMonthlyWorkload(any(), anyInt(), anyInt());
    }

    @Test
    @DisplayName("una base de datos que no responde (sin conexion, consulta vencida) responde 503 sin filtrar el mensaje")
    void get_baseNoDisponible_responde503() throws Exception {
        for (RuntimeException failure : List.of(
                new org.springframework.dao.DataAccessResourceFailureException("mongodb://app:secreto@host:27017/db"),
                new org.springframework.transaction.CannotCreateTransactionException("secreto"),
                new org.springframework.dao.QueryTimeoutException("secreto"),
                new org.springframework.dao.TransientDataAccessResourceException("secreto"))) {
            doThrow(failure).when(service).getWorkload(any());

            mockMvc.perform(get("/api/trainer-workloads/John.Doe").with(tokens.asReader()))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(header().string("Retry-After", "1"))
                    .andExpect(content().string(not(containsString("secreto"))));
        }
    }

    @Test
    @DisplayName("un error inesperado responde 500 generico, sin filtrar el mensaje de la excepcion")
    void get_errorInesperado_responde500Generico() throws Exception {
        doThrow(new IllegalStateException("detalle interno que no debe salir")).when(service).getWorkload(any());

        mockMvc.perform(get("/api/trainer-workloads/John.Doe").with(tokens.asReader()))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.detail").value("Ocurrio un error inesperado"))
                .andExpect(content().string(not(containsString("detalle interno"))));
    }
}
