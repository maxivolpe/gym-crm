package com.gymcrm.workload.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.security.Principal;

/**
 * Responde 403 cuando el token ES valido pero no trae el scope que pide la operacion (p. ej. un token
 * de solo lectura intentando registrar un aviso). Se distingue del 401: la identidad esta clara, lo
 * que falta es el permiso.
 */
@Component
public class RestAccessDeniedHandler implements AccessDeniedHandler {

    static final String DETAIL = "El token no tiene el permiso (scope) necesario para esta operacion";

    private static final Logger log = LoggerFactory.getLogger(RestAccessDeniedHandler.class);

    private final ProblemDetailWriter writer;

    public RestAccessDeniedHandler(ProblemDetailWriter writer) {
        this.writer = writer;
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException accessDeniedException) throws IOException {
        Principal caller = request.getUserPrincipal();
        log.warn("Acceso denegado ({} {}): al llamador '{}' le falta el scope requerido", request.getMethod(),
                request.getRequestURI(), caller != null ? caller.getName() : "desconocido");
        writer.write(response, HttpStatus.FORBIDDEN, DETAIL);
    }
}
