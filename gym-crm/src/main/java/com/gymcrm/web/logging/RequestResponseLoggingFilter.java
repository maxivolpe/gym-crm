package com.gymcrm.web.logging;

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
 * Nivel 2 de logging (Nota 17.2): que endpoint se llamo, que request llego y con que status/cuerpo
 * respondio el service (200 o error, con su mensaje). Es un {@link jakarta.servlet.Filter} y no un
 * {@code @Around} sobre los controllers: solo un filtro corre lo bastante temprano para envolver
 * request/response ANTES de que los argument resolvers de Spring MVC consuman el body, que es lo
 * que permite leerlo despues sin interferir con el binding normal.
 *
 * <p>Nunca loguea cabeceras (asi que {@code Authorization} jamas llega al log) y enmascara los
 * campos sensibles del body via {@link SensitiveDataRedactor} antes de escribir la linea.</p>
 */
@Component
@Order(TransactionIdFilter.ORDER + 1)
public class RequestResponseLoggingFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(RequestResponseLoggingFilter.class);
    private static final int MAX_LOGGED_BODY_LENGTH = 2000;

    /**
     * Fuera del log por request: la documentacion (Swagger) y Actuator. Prometheus scrapea
     * /actuator/prometheus cada pocos segundos y su respuesta es todo el texto de metricas: loguearlo
     * taparia el log de la API con ruido sin valor de negocio.
     */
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

    /** URI + query string (los filtros de los listados viajan ahi), con los params sensibles enmascarados. */
    private String requestTarget(HttpServletRequest request) {
        String query = request.getQueryString();
        return query == null ? request.getRequestURI()
                : request.getRequestURI() + "?" + SensitiveDataRedactor.redactQueryString(query);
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
