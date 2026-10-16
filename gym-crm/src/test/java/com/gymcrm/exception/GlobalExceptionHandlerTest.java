package com.gymcrm.exception;

import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;

import java.time.Duration;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    @Test
    void handleAuthentication_devuelve401ConElMensaje() {
        ResponseEntity<ProblemDetail> response = handler.handleAuthentication(
                new AuthenticationException("Credenciales invalidas"));

        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
        assertEquals("Credenciales invalidas", response.getBody().getDetail());
    }

    @Test
    void handleAccountLocked_devuelve429ConRetryAfterEnSegundosRedondeadosHaciaArriba() {
        ResponseEntity<ProblemDetail> response = handler.handleAccountLocked(
                new AccountLockedException("bloqueado", Duration.ofSeconds(269, 400_000_000)));

        assertEquals(HttpStatus.TOO_MANY_REQUESTS, response.getStatusCode());
        assertEquals("270", response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER));
        assertEquals("bloqueado", response.getBody().getDetail());
    }

    @Test
    void handleAccessDenied_devuelve403() {
        ResponseEntity<ProblemDetail> response = handler.handleAccessDenied(
                new AccessDeniedException("no autorizado"));

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
    }

    @Test
    void handleEntityNotFound_devuelve404() {
        ResponseEntity<ProblemDetail> response = handler.handleEntityNotFound(
                new EntityNotFoundException("no existe"));

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
    }

    @Test
    void handleConflict_devuelve409() {
        ResponseEntity<ProblemDetail> response = handler.handleConflict(
                new ConflictException("ya esta activo"));

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
    }

    @Test
    void handleValidation_devuelve400() {
        ResponseEntity<ProblemDetail> response = handler.handleValidation(
                new ValidationException("campo obligatorio"));

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
    }

    @Test
    void handleConstraintViolation_devuelve400() {
        ResponseEntity<ProblemDetail> response = handler.handleConstraintViolation(
                new ConstraintViolationException("username invalido", Set.of()));

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
    }

    @Test
    void handleUnexpected_devuelve500YMensajeGenerico_noFiltraElOriginal() {
        ResponseEntity<ProblemDetail> response = handler.handleUnexpected(
                new RuntimeException("detalle interno sensible: SELECT * FROM users"));

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        assertEquals("Ocurrio un error inesperado", response.getBody().getDetail());
    }

    @Test
    void respond_conTransactionIdEnMdc_loAgregaAlProblemDetail() {
        MDC.put("transactionId", "tx-123");

        ResponseEntity<ProblemDetail> response = handler.handleEntityNotFound(
                new EntityNotFoundException("no existe"));

        assertEquals("tx-123", response.getBody().getProperties().get("transactionId"));
    }

    @Test
    void respond_sinTransactionIdEnMdc_noAgregaLaPropiedad() {
        ResponseEntity<ProblemDetail> response = handler.handleEntityNotFound(
                new EntityNotFoundException("no existe"));

        Object properties = response.getBody().getProperties();
        if (properties != null) {
            assertNull(((java.util.Map<?, ?>) properties).get("transactionId"));
        }
    }
}
