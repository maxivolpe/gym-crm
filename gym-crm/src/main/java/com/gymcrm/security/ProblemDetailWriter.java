package com.gymcrm.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gymcrm.exception.ProblemDetails;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Escribe un {@link org.springframework.http.ProblemDetail} directamente en la respuesta. Los
 * errores de seguridad (401, 403) se producen en los filtros, antes de que exista un controller, asi
 * que {@code GlobalExceptionHandler} (un {@code @ControllerAdvice}) no los ve: hay que serializarlos
 * a mano. Usa el {@link ObjectMapper} de Spring Boot, el mismo que arma las demas respuestas, para
 * que el JSON sea identico.
 */
@Component
public class ProblemDetailWriter {

    private final ObjectMapper objectMapper;

    public ProblemDetailWriter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public void write(HttpServletResponse response, HttpStatus status, String detail) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        objectMapper.writeValue(response.getOutputStream(), ProblemDetails.of(status, detail));
    }
}
