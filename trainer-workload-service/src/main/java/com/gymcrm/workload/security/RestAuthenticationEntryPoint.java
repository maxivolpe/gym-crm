package com.gymcrm.workload.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * Responde 401 cuando un request SIN autenticar llega a un endpoint protegido: token ausente, mal
 * formado, con firma incorrecta, vencido, de otro emisor o dirigido a otro servicio. Por defecto Spring
 * Security contestaria con un cuerpo vacio; la API tiene que contestar siempre con un ProblemDetail.
 *
 * <p>El detalle que ve el cliente es el mismo para todos los motivos: decirle a quien llama si el token
 * "vencio" o "tiene mala firma" solo ayuda a ajustar intentos. El motivo real queda en el log del
 * servidor (nunca el token). La cabecera {@code WWW-Authenticate: Bearer} la exige el RFC 6750.</p>
 */
@Component
public class RestAuthenticationEntryPoint implements AuthenticationEntryPoint {

    static final String DETAIL = "Autenticacion requerida: falta el token Bearer o es invalido, "
            + "esta vencido o no esta dirigido a este servicio";

    private static final Logger log = LoggerFactory.getLogger(RestAuthenticationEntryPoint.class);

    private final ProblemDetailWriter writer;

    public RestAuthenticationEntryPoint(ProblemDetailWriter writer) {
        this.writer = writer;
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        log.warn("Request no autenticado ({} {}): {}", request.getMethod(), request.getRequestURI(),
                authException.getMessage());
        response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        writer.write(response, HttpStatus.UNAUTHORIZED, DETAIL);
    }
}
