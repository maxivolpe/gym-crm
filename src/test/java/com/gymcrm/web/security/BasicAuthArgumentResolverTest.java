package com.gymcrm.web.security;

import com.gymcrm.exception.AuthenticationException;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.MethodParameter;
import org.springframework.web.context.request.NativeWebRequest;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BasicAuthArgumentResolverTest {

    @Mock
    private NativeWebRequest webRequest;
    @Mock
    private HttpServletRequest servletRequest;

    private final BasicAuthArgumentResolver resolver = new BasicAuthArgumentResolver();

    private void givenHeader(String header) {
        when(webRequest.getNativeRequest(HttpServletRequest.class)).thenReturn(servletRequest);
        when(servletRequest.getHeader("Authorization")).thenReturn(header);
    }

    private String basic(String username, String password) {
        String raw = username + ":" + password;
        return "Basic " + Base64.getEncoder().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void resolveArgument_headerValido_devuelveCredentials() {
        givenHeader(basic("Ana.Lopez", "pw"));

        Object result = resolver.resolveArgument(null, null, webRequest, null);

        assertEquals(new Credentials("Ana.Lopez", "pw"), result);
    }

    @Test
    void resolveArgument_sinHeader_lanzaAuthenticationException() {
        givenHeader(null);

        assertThrows(AuthenticationException.class, () ->
                resolver.resolveArgument(null, null, webRequest, null));
    }

    @Test
    void resolveArgument_esquemaDistintoDeBasic_lanzaAuthenticationException() {
        givenHeader("Bearer algun.token.jwt");

        assertThrows(AuthenticationException.class, () ->
                resolver.resolveArgument(null, null, webRequest, null));
    }

    @Test
    void resolveArgument_base64Invalido_lanzaAuthenticationException() {
        givenHeader("Basic %%%no-es-base64%%%");

        assertThrows(AuthenticationException.class, () ->
                resolver.resolveArgument(null, null, webRequest, null));
    }

    @Test
    void resolveArgument_sinSeparadorDosPuntos_lanzaAuthenticationException() {
        String noSeparator = Base64.getEncoder().encodeToString("Ana.Lopezpw".getBytes(StandardCharsets.UTF_8));
        givenHeader("Basic " + noSeparator);

        assertThrows(AuthenticationException.class, () ->
                resolver.resolveArgument(null, null, webRequest, null));
    }

    @Test
    void resolveArgument_usernameEnBlanco_lanzaAuthenticationException() {
        givenHeader(basic(" ", "pw"));

        assertThrows(AuthenticationException.class, () ->
                resolver.resolveArgument(null, null, webRequest, null));
    }

    @Test
    void resolveArgument_passwordEnBlanco_lanzaAuthenticationException() {
        givenHeader(basic("Ana.Lopez", " "));

        assertThrows(AuthenticationException.class, () ->
                resolver.resolveArgument(null, null, webRequest, null));
    }

    @Test
    void supportsParameter_soloCredentialsConAuthPrincipal() throws NoSuchMethodException {
        MethodParameter withAnnotation = new MethodParameter(
                Probe.class.getDeclaredMethod("withAnnotation", Credentials.class), 0);
        MethodParameter withoutAnnotation = new MethodParameter(
                Probe.class.getDeclaredMethod("withoutAnnotation", Credentials.class), 0);

        assertTrue(resolver.supportsParameter(withAnnotation));
        assertFalse(resolver.supportsParameter(withoutAnnotation));
    }

    @SuppressWarnings("unused")
    private static class Probe {
        void withAnnotation(@AuthPrincipal Credentials credentials) {
        }

        void withoutAnnotation(Credentials credentials) {
        }
    }
}
