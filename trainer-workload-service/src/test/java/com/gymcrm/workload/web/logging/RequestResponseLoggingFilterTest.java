package com.gymcrm.workload.web.logging;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RequestResponseLoggingFilterTest {

    private final RequestResponseLoggingFilter filter = new RequestResponseLoggingFilter();
    private final Logger logger = (Logger) LoggerFactory.getLogger(RequestResponseLoggingFilter.class);
    private ListAppender<ILoggingEvent> appender;

    @BeforeEach
    void attachAppender() {
        appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
    }

    @AfterEach
    void detachAppender() {
        logger.detachAppender(appender);
    }

    private MockHttpServletRequest post(String uri, String body) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", uri);
        request.setContentType("application/json");
        request.setContent(body.getBytes(StandardCharsets.UTF_8));
        return request;
    }

    /** Corre el filtro con una cadena que LEE el body (como el controller) y responde con status y cuerpo dados. */
    private MockHttpServletResponse run(MockHttpServletRequest request, int status, String responseBody)
            throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, (req, res) -> {
            req.getInputStream().readAllBytes();
            ((jakarta.servlet.http.HttpServletResponse) res).setStatus(status);
            res.getWriter().write(responseBody);
        });
        return response;
    }

    private List<String> logged() {
        return appender.list.stream().map(ILoggingEvent::getFormattedMessage).toList();
    }

    @Test
    @DisplayName("deja UNA linea por request con endpoint, request, status y respuesta")
    void unaLineaPorRequest() throws Exception {
        run(post("/api/trainer-workloads", "{\"trainerUsername\":\"John.Doe\"}"), 200, "");

        assertThat(logged()).hasSize(1);
        assertThat(logged().get(0)).contains("HTTP POST /api/trainer-workloads")
                .contains("request: {\"trainerUsername\":\"John.Doe\"}").contains("response status: 200");
    }

    @Test
    @DisplayName("loguea el mensaje de un error (el ProblemDetail) junto con su status")
    void conError_logueaStatusYMensaje() throws Exception {
        run(post("/api/trainer-workloads", "{}"), 400, "{\"status\":400,\"detail\":\"Validacion fallida\"}");

        assertThat(logged().get(0)).contains("response status: 400").contains("Validacion fallida");
    }

    @Test
    @DisplayName("el cliente igual recibe su respuesta completa (el filtro solo la copia)")
    void larespuestaLlegaIntacta() throws Exception {
        MockHttpServletResponse response = run(post("/api/trainer-workloads", "{}"), 200, "{\"ok\":true}");

        assertThat(response.getContentAsString()).isEqualTo("{\"ok\":true}");
    }

    @Test
    @DisplayName("nunca loguea cabeceras: el token Authorization no puede llegar al log")
    void nuncaLogueaCabeceras() throws Exception {
        MockHttpServletRequest request = post("/api/trainer-workloads", "{}");
        request.addHeader("Authorization", "Bearer SECRET-TOKEN-VALUE");

        run(request, 200, "");

        assertThat(logged().get(0)).doesNotContain("SECRET-TOKEN-VALUE").doesNotContain("Bearer");
    }

    @Test
    @DisplayName("enmascara access_token en la URL y campos sensibles en el cuerpo")
    void enmascaraTokensEnUrlYCuerpo() throws Exception {
        MockHttpServletRequest request = post("/api/trainer-workloads", "{\"token\":\"BODY-SECRET\",\"ok\":1}");
        request.setQueryString("access_token=URL-SECRET&page=2");

        run(request, 401, "");

        assertThat(logged().get(0)).doesNotContain("URL-SECRET").doesNotContain("BODY-SECRET")
                .contains("access_token=***&page=2").contains("\"token\":\"***\"");
    }

    @Test
    @DisplayName("un cuerpo que no es JSON no se loguea (falla cerrado)")
    void cuerpoNoJson_seOmite() throws Exception {
        run(post("/api/trainer-workloads", "esto-no-es-json {\"token\":\"x\""), 400, "");

        assertThat(logged().get(0)).contains(SensitiveDataRedactor.UNPARSEABLE_BODY).doesNotContain("esto-no-es-json");
    }

    @Test
    @DisplayName("la URI viene del cliente: sus saltos de linea no pueden falsificar lineas de log")
    void uriConSaltosDeLinea_seSanea() throws Exception {
        run(post("/api/x\nHTTP GET /admin response status: 200 FALSO", "{}"), 404, "");

        assertThat(logged()).hasSize(1);
        assertThat(logged().get(0)).doesNotContain("\n").doesNotContain("\r");
    }

    @Test
    @DisplayName("un cuerpo enorme se trunca")
    void cuerpoEnorme_seTrunca() throws Exception {
        run(post("/api/trainer-workloads", "{\"a\":\"" + "x".repeat(5000) + "\"}"), 400, "");

        assertThat(logged().get(0)).contains("...(truncado)").hasSizeLessThan(4500);
    }

    @Test
    @DisplayName("Actuator y la documentacion Swagger no se loguean (Eureka y Prometheus los consultan todo el tiempo)")
    void rutasDeInfraestructura_noSeLoguean() throws Exception {
        for (String uri : List.of("/actuator/health", "/swagger-ui/index.html", "/v3/api-docs")) {
            filter.doFilter(new MockHttpServletRequest("GET", uri), new MockHttpServletResponse(), new MockFilterChain());
        }

        assertThat(logged()).isEmpty();
    }
}
