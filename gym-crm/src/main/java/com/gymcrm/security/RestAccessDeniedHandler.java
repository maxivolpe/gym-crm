package com.gymcrm.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * Responde 403 cuando un usuario AUTENTICADO no tiene permiso para el recurso, en el mismo formato
 * ProblemDetail que el resto de la API. (Hoy las reglas de pertenencia -"solo tu propio perfil"- las
 * aplica {@link SelfAccessGuard}, que lanza la AccessDeniedException del dominio y la traduce
 * {@code GlobalExceptionHandler}; este handler cubre las reglas que declare la cadena de filtros.)
 */
@Component
public class RestAccessDeniedHandler implements AccessDeniedHandler {

    static final String DETAIL = "No tenes permiso para acceder a este recurso";

    private final ProblemDetailWriter writer;

    public RestAccessDeniedHandler(ProblemDetailWriter writer) {
        this.writer = writer;
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException accessDeniedException) throws IOException {
        writer.write(response, HttpStatus.FORBIDDEN, DETAIL);
    }
}
