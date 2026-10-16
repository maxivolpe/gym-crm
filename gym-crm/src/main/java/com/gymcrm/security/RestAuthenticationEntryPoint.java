package com.gymcrm.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * Responde 401 cuando un request SIN autenticar llega a un endpoint protegido (token ausente,
 * vencido, adulterado o revocado). Por defecto Spring Security contestaria con un cuerpo vacio o
 * una pagina HTML; la API tiene que contestar siempre con un ProblemDetail JSON.
 *
 * <p>El detalle es deliberadamente el mismo para todos los motivos: decirle a un atacante si un
 * token "vencio" o "tiene mala firma" solo le ayuda a ajustar sus intentos. El motivo real queda en
 * el log del servidor (lo escribe {@code JwtAuthenticationFilter}). La cabecera
 * {@code WWW-Authenticate: Bearer} es la que exige el RFC 6750 en un 401.</p>
 */
@Component
public class RestAuthenticationEntryPoint implements AuthenticationEntryPoint {

    static final String DETAIL = "Autenticacion requerida: falta el token Bearer o es invalido, expirado o fue revocado";

    private final ProblemDetailWriter writer;

    public RestAuthenticationEntryPoint(ProblemDetailWriter writer) {
        this.writer = writer;
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        writer.write(response, HttpStatus.UNAUTHORIZED, DETAIL);
    }
}
