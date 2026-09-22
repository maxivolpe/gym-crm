package com.gymcrm.web.security;

import com.gymcrm.exception.AuthenticationException;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.MethodParameter;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * Decodifica la cabecera {@code Authorization: Basic base64(username:password)} en un
 * {@link Credentials} para cualquier parametro de controller anotado con {@link AuthPrincipal}
 * (Nota 3: toda funcion salvo el alta de perfiles se ejecuta solo tras autenticar). Cualquier
 * problema con la cabecera (ausente, esquema distinto de Basic, Base64 invalido, sin separador
 * ':', usuario o password en blanco) se trata igual que una credencial invalida: se reutiliza
 * {@link AuthenticationException} (401 via {@code GlobalExceptionHandler}) en vez de sumar un tipo
 * de excepcion nuevo para "no te autenticaste bien".
 */
public class BasicAuthArgumentResolver implements HandlerMethodArgumentResolver {

    private static final Logger log = LoggerFactory.getLogger(BasicAuthArgumentResolver.class);
    private static final String BASIC_PREFIX = "Basic ";

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.getParameterType() == Credentials.class
                && parameter.hasParameterAnnotation(AuthPrincipal.class);
    }

    @Override
    public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer mavContainer,
                                   NativeWebRequest webRequest, WebDataBinderFactory binderFactory) {
        HttpServletRequest request = webRequest.getNativeRequest(HttpServletRequest.class);
        String header = request != null ? request.getHeader("Authorization") : null;

        if (header == null || !header.startsWith(BASIC_PREFIX)) {
            throw new AuthenticationException("Falta o es invalida la cabecera 'Authorization: Basic'");
        }

        String decoded;
        try {
            byte[] raw = Base64.getDecoder().decode(header.substring(BASIC_PREFIX.length()).trim());
            decoded = new String(raw, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            throw new AuthenticationException("La cabecera 'Authorization' no es Base64 valido");
        }

        int separator = decoded.indexOf(':');
        if (separator < 0) {
            throw new AuthenticationException("La cabecera 'Authorization' no tiene el formato username:password");
        }

        String username = decoded.substring(0, separator);
        String password = decoded.substring(separator + 1);
        if (username.isBlank() || password.isBlank()) {
            throw new AuthenticationException("Username y password de 'Authorization' no pueden estar vacios");
        }
        // Solo el username: la verificacion real la hace el service, y el password jamas se loguea.
        log.debug("Credenciales Basic decodificadas para username={}", username);
        return new Credentials(username, password);
    }
}
