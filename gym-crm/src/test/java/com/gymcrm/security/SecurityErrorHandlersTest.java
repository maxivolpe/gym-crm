package com.gymcrm.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.access.AccessDeniedException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Los 401/403 que se resuelven en los filtros de Spring Security tienen que salir como ProblemDetail JSON, igual que el resto de la API. */
class SecurityErrorHandlersTest {

    // El mismo ObjectMapper que arma Spring Boot (con el mixin de ProblemDetail): el JSON es identico al del resto de la API.
    private final ObjectMapper objectMapper = Jackson2ObjectMapperBuilder.json().build();
    private final ProblemDetailWriter writer = new ProblemDetailWriter(objectMapper);

    private final MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/trainees/Ana.Lopez");
    private MockHttpServletResponse response;

    @BeforeEach
    void setUp() {
        response = new MockHttpServletResponse();
        MDC.put("transactionId", "tx-123");
    }

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    private JsonNode body() throws Exception {
        return objectMapper.readTree(response.getContentAsString());
    }

    @Test
    void entryPoint_respondeProblemDetail401_conWwwAuthenticateBearerYTransactionId() throws Exception {
        new RestAuthenticationEntryPoint(writer).commence(request, response, new BadCredentialsException("x"));

        assertEquals(401, response.getStatus());
        assertEquals("Bearer", response.getHeader(HttpHeaders.WWW_AUTHENTICATE));
        assertTrue(response.getContentType().startsWith(MediaType.APPLICATION_PROBLEM_JSON_VALUE));
        assertEquals(401, body().get("status").asInt());
        assertEquals("Unauthorized", body().get("title").asText());
        assertEquals(RestAuthenticationEntryPoint.DETAIL, body().get("detail").asText());
        assertEquals("tx-123", body().get("transactionId").asText());
    }

    @Test
    void entryPoint_elDetalleNoDistingueElMotivo_paraNoAyudarAUnAtacante() throws Exception {
        new RestAuthenticationEntryPoint(writer).commence(request, response,
                new BadCredentialsException("firma invalida: detalle interno"));

        assertFalse(response.getContentAsString().contains("detalle interno"));
    }

    @Test
    void accessDeniedHandler_respondeProblemDetail403() throws Exception {
        new RestAccessDeniedHandler(writer).handle(request, response, new AccessDeniedException("x"));

        assertEquals(403, response.getStatus());
        assertEquals(RestAccessDeniedHandler.DETAIL, body().get("detail").asText());
        assertEquals("tx-123", body().get("transactionId").asText());
    }

    @Test
    void writer_sinTransactionIdEnElMdc_omiteLaPropiedad() throws Exception {
        MDC.clear();

        writer.write(response, HttpStatus.FORBIDDEN, "detalle");

        assertFalse(body().has("transactionId"));
        assertEquals("detalle", body().get("detail").asText());
    }
}
