package com.gymcrm.security.jwt;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.gymcrm.security.AuthenticatedUser;
import com.gymcrm.support.MutableClock;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtAuthenticationFilterTest {

    private MutableClock clock;
    private JwtService jwtService;
    private InMemoryRevokedTokenStore revokedTokens;
    private JwtAuthenticationFilter filter;

    private MockHttpServletRequest request;
    private MockHttpServletResponse response;
    private MockFilterChain chain;

    private Logger filterLogger;
    private ListAppender<ILoggingEvent> logs;

    @BeforeEach
    void setUp() {
        clock = MutableClock.startingAt2026();
        jwtService = new JwtService(
                Keys.hmacShaKeyFor("clave-de-prueba-para-el-filtro-con-mas-de-32-bytes".getBytes(StandardCharsets.UTF_8)),
                new JwtProperties(null, Duration.ofMinutes(30), "gym-crm"), clock);
        revokedTokens = new InMemoryRevokedTokenStore(clock);
        filter = new JwtAuthenticationFilter(jwtService, revokedTokens);

        request = new MockHttpServletRequest("GET", "/api/trainees/Ana.Lopez");
        response = new MockHttpServletResponse();
        chain = new MockFilterChain();
        SecurityContextHolder.clearContext();

        filterLogger = (Logger) LoggerFactory.getLogger(JwtAuthenticationFilter.class);
        logs = new ListAppender<>();
        logs.start();
        filterLogger.addAppender(logs);
    }

    @AfterEach
    void tearDown() {
        filterLogger.detachAppender(logs);
        SecurityContextHolder.clearContext();
    }

    private void run() throws Exception {
        filter.doFilter(request, response, chain);
    }

    private void assertNotAuthenticatedButRequestContinues() {
        assertNull(SecurityContextHolder.getContext().getAuthentication());
        assertNotNull(chain.getRequest(), "el filtro nunca corta el request: lo decide el resto de la cadena");
        assertEquals(200, response.getStatus());
    }

    @Test
    void tokenValido_dejaElUsuarioAutenticadoEnElContexto() throws Exception {
        IssuedToken issued = jwtService.issue("Ana.Lopez");
        request.addHeader("Authorization", "Bearer " + issued.value());

        run();

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        assertTrue(authentication.isAuthenticated());
        AuthenticatedUser principal = (AuthenticatedUser) authentication.getPrincipal();
        assertEquals("Ana.Lopez", principal.username());
        assertEquals(issued.expiresAt(), principal.expiresAt());
        assertEquals("Ana.Lopez", authentication.getName());
        assertTrue(authentication.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_USER")));
        assertNull(authentication.getCredentials(), "el token no queda guardado como credencial");
        assertNotNull(chain.getRequest());
    }

    @Test
    void esquemaBearerEnMinusculas_seAcepta() throws Exception {
        request.addHeader("Authorization", "bearer " + jwtService.issue("Ana.Lopez").value());

        run();

        assertEquals("Ana.Lopez", SecurityContextHolder.getContext().getAuthentication().getName());
    }

    @Test
    void sinCabeceraAuthorization_noAutentica() throws Exception {
        run();

        assertNotAuthenticatedButRequestContinues();
    }

    @Test
    void esquemaDistintoDeBearer_noAutentica() throws Exception {
        request.addHeader("Authorization", "Basic QW5hLkxvcGV6OnB3");

        run();

        assertNotAuthenticatedButRequestContinues();
    }

    @Test
    void bearerSinToken_noAutentica() throws Exception {
        request.addHeader("Authorization", "Bearer    ");

        run();

        assertNotAuthenticatedButRequestContinues();
    }

    @Test
    void tokenInvalido_noAutentica_peroElRequestSigue() throws Exception {
        request.addHeader("Authorization", "Bearer esto.no.es-un-jwt");

        run();

        assertNotAuthenticatedButRequestContinues();
    }

    @Test
    void tokenVencido_noAutentica() throws Exception {
        request.addHeader("Authorization", "Bearer " + jwtService.issue("Ana.Lopez").value());
        clock.advance(Duration.ofMinutes(31));

        run();

        assertNotAuthenticatedButRequestContinues();
    }

    @Test
    void tokenRevocado_noAutentica() throws Exception {
        IssuedToken issued = jwtService.issue("Ana.Lopez");
        revokedTokens.revoke(jwtService.parse(issued.value()).tokenId(), issued.expiresAt());
        request.addHeader("Authorization", "Bearer " + issued.value());

        run();

        assertNotAuthenticatedButRequestContinues();
    }

    @Test
    void elRechazoSeLoguea_conElMotivo_peroNuncaConElToken() throws Exception {
        String token = jwtService.issue("Ana.Lopez").value();
        request.addHeader("Authorization", "Bearer " + token + "adulterado");

        run();

        String log = logs.list.stream().map(ILoggingEvent::getFormattedMessage).reduce("", String::concat);
        assertTrue(log.contains("INVALID"));
        assertTrue(log.contains("/api/trainees/Ana.Lopez"));
        assertTrue(!log.contains(token) && !log.contains("eyJ"), "el token es una credencial: no va al log");
    }
}
