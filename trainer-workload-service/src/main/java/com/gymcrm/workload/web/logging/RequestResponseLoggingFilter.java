package com.gymcrm.workload.web.logging;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingRequestWrapper;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Nivel 2 de logging (Task_Microservices, punto 8): UNA linea por request con que endpoint se llamo, que
 * request llego y con que status y cuerpo respondio este servicio (200 o el error con su mensaje). La linea
 * lleva el {@code transactionId} (lo agrega el patron de logback), el mismo que gym-crm genero para la operacion.
 *
 * <p>Es un {@link jakarta.servlet.Filter} y corre antes que Spring Security, asi tambien deja constancia de lo
 * que la seguridad rechaza (401, 403). Nunca loguea cabeceras ({@code Authorization} jamas llega al log) y
 * enmascara los campos sensibles via {@link SensitiveDataRedactor}.</p>
 */
@Component
@Order(TransactionIdFilter.ORDER + 1)
public class RequestResponseLoggingFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(RequestResponseLoggingFilter.class);
    private static final int MAX_LOGGED_BODY_LENGTH = 2000;

    /** Fuera del log por request: la documentacion y Actuator (Eureka chequea el health cada pocos segundos). */
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String uri = request.getRequestURI();
        return uri.startsWith("/swagger-ui") || uri.startsWith("/v3/api-docs") || uri.startsWith("/actuator");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        ContentCachingRequestWrapper wrappedRequest = new ContentCachingRequestWrapper(request);
        ContentCachingResponseWrapper wrappedResponse = new ContentCachingResponseWrapper(response);
        try {
            filterChain.doFilter(wrappedRequest, wrappedResponse);
        } finally {
            log.info("HTTP {} {} | request: {} | response status: {} | response: {}",
                    wrappedRequest.getMethod(),
                    requestTarget(wrappedRequest),
                    redactedBody(wrappedRequest.getContentAsByteArray()),
                    wrappedResponse.getStatus(),
                    redactedBody(wrappedResponse.getContentAsByteArray()));
            // ContentCachingResponseWrapper solo bufferea: sin esto el cliente real recibe un body vacio.
            wrappedResponse.copyBodyToResponse();
        }
    }

    private String requestTarget(HttpServletRequest request) {
        String query = request.getQueryString();
        return query == null ? sanitize(request.getRequestURI())
                : sanitize(request.getRequestURI()) + "?" + sanitize(SensitiveDataRedactor.redactQueryString(query));
    }

    /** La URI viene del cliente: se le sacan los saltos de linea para que no pueda falsificar lineas de log. */
    private static String sanitize(String value) {
        return value.replaceAll("[\\r\\n\\t]", "_");
    }

    private String redactedBody(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            return "";
        }
        String redacted = SensitiveDataRedactor.redactJson(new String(bytes, StandardCharsets.UTF_8));
        return redacted.length() > MAX_LOGGED_BODY_LENGTH
                ? redacted.substring(0, MAX_LOGGED_BODY_LENGTH) + "...(truncado)"
                : redacted;
    }
}
