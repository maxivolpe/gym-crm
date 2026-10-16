package com.gymcrm.security;

import com.gymcrm.security.jwt.RevokedTokenStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.web.AuthenticationEntryPoint;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class LogoutHandlersTest {

    private static final Instant EXPIRES_AT = Instant.parse("2026-01-15T10:30:00Z");

    @Mock
    private RevokedTokenStore revokedTokenStore;
    @Mock
    private AuthenticationEntryPoint entryPoint;

    private final MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/logout");
    private MockHttpServletResponse response;

    @BeforeEach
    void setUp() {
        response = new MockHttpServletResponse();
    }

    private static Authentication authenticated(Object principal) {
        return UsernamePasswordAuthenticationToken.authenticated(principal, null, AuthorityUtils.createAuthorityList("ROLE_USER"));
    }

    // --- RevokeTokenLogoutHandler --------------------------------------------------------------

    @Test
    void revokeHandler_conUsuarioAutenticado_revocaSuToken() {
        Authentication authentication = authenticated(new AuthenticatedUser("Ana.Lopez", "jti-1", EXPIRES_AT));

        new RevokeTokenLogoutHandler(revokedTokenStore).logout(request, response, authentication);

        verify(revokedTokenStore).revoke("jti-1", EXPIRES_AT);
    }

    @Test
    void revokeHandler_sinAutenticacion_noRevocaNada() {
        new RevokeTokenLogoutHandler(revokedTokenStore).logout(request, response, null);

        verifyNoInteractions(revokedTokenStore);
    }

    @Test
    void revokeHandler_conPrincipalQueNoEsDeNuestroToken_noRevocaNada() {
        new RevokeTokenLogoutHandler(revokedTokenStore).logout(request, response, authenticated("anonymousUser"));

        verify(revokedTokenStore, never()).revoke(any(), any());
    }

    // --- BearerLogoutSuccessHandler ------------------------------------------------------------

    @Test
    void successHandler_conTokenValido_responde204() throws Exception {
        Authentication authentication = authenticated(new AuthenticatedUser("Ana.Lopez", "jti-1", EXPIRES_AT));

        new BearerLogoutSuccessHandler(entryPoint).onLogoutSuccess(request, response, authentication);

        assertEquals(204, response.getStatus());
        verifyNoInteractions(entryPoint);
    }

    @Test
    void successHandler_sinTokenValido_respondeConElEntryPointDe401() throws Exception {
        new BearerLogoutSuccessHandler(entryPoint).onLogoutSuccess(request, response, null);

        ArgumentCaptor<org.springframework.security.core.AuthenticationException> captor =
                ArgumentCaptor.forClass(org.springframework.security.core.AuthenticationException.class);
        verify(entryPoint).commence(any(), any(), captor.capture());
        assertEquals(InsufficientAuthenticationException.class, captor.getValue().getClass());
    }
}
