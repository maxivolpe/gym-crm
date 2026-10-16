package com.gymcrm.security;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.authentication.logout.LogoutSuccessHandler;

import java.io.IOException;

/**
 * Cierra el request de logout: 204 si habia un token valido (que {@link RevokeTokenLogoutHandler} ya
 * revoco) y 401 si no. El logout es una operacion como cualquier otra (Nota 2: todo salvo el alta de
 * perfiles exige autenticacion), asi que un logout sin token no "tiene exito en silencio".
 *
 * <p>Que {@code authentication} no sea null cuando el token es valido lo garantiza el orden de la
 * cadena: {@code JwtAuthenticationFilter} corre ANTES que el {@code LogoutFilter} (ver
 * {@code SecurityConfig}).</p>
 */
public class BearerLogoutSuccessHandler implements LogoutSuccessHandler {

    private final AuthenticationEntryPoint entryPoint;

    public BearerLogoutSuccessHandler(AuthenticationEntryPoint entryPoint) {
        this.entryPoint = entryPoint;
    }

    @Override
    public void onLogoutSuccess(HttpServletRequest request, HttpServletResponse response,
                                Authentication authentication) throws IOException, ServletException {
        if (authentication == null) {
            entryPoint.commence(request, response,
                    new InsufficientAuthenticationException("Logout sin un token Bearer valido"));
            return;
        }
        response.setStatus(HttpStatus.NO_CONTENT.value());
    }
}
