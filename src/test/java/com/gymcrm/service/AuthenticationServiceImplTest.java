package com.gymcrm.service;

import com.gymcrm.dao.UserDao;
import com.gymcrm.domain.User;
import com.gymcrm.exception.AccountLockedException;
import com.gymcrm.exception.AuthenticationException;
import com.gymcrm.exception.EntityNotFoundException;
import com.gymcrm.exception.ValidationException;
import com.gymcrm.security.bruteforce.LoginAttemptService;
import com.gymcrm.security.jwt.IssuedToken;
import com.gymcrm.security.jwt.JwtService;
import com.gymcrm.support.MutableClock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthenticationServiceImplTest {

    @Mock
    private AuthenticationManager authenticationManager;
    @Mock
    private LoginAttemptService loginAttemptService;
    @Mock
    private JwtService jwtService;
    @Mock
    private UserDao userDao;
    @Mock
    private PasswordEncoder passwordEncoder;

    private MutableClock clock;
    private AuthenticationServiceImpl service;

    private final IssuedToken token = new IssuedToken("jwt-firmado",
            Instant.parse("2026-01-15T10:00:00Z"), Instant.parse("2026-01-15T10:30:00Z"));

    @BeforeEach
    void setUp() {
        clock = MutableClock.startingAt2026();
        service = new AuthenticationServiceImpl(authenticationManager, loginAttemptService, jwtService,
                userDao, passwordEncoder, clock);
        // Sin stub, Mockito devolveria null (no un Optional): "no esta bloqueado" es el caso base.
        lenient().when(loginAttemptService.beginAttempt(any())).thenReturn(Optional.empty());
        lenient().when(loginAttemptService.blockedUntil(any())).thenReturn(Optional.empty());
    }

    // --- login ---------------------------------------------------------------------------------

    @Test
    void login_conCredencialesValidas_autenticaConSpringSecurityYEmiteElToken() {
        when(jwtService.issue("Ana.Lopez")).thenReturn(token);

        IssuedToken result = service.login("Ana.Lopez", "secret");

        assertSame(token, result);
        ArgumentCaptor<Authentication> captor = ArgumentCaptor.forClass(Authentication.class);
        verify(authenticationManager).authenticate(captor.capture());
        assertEquals("Ana.Lopez", captor.getValue().getPrincipal());
        assertEquals("secret", captor.getValue().getCredentials());
        assertEquals(false, captor.getValue().isAuthenticated());
        verify(loginAttemptService).beginAttempt("Ana.Lopez");
        verify(loginAttemptService).recordSuccess("Ana.Lopez");
    }

    @Test
    void login_conCredencialesInvalidas_lanzaAuthenticationException_registraElFalloYNoEmiteToken() {
        when(authenticationManager.authenticate(any())).thenThrow(new BadCredentialsException("x"));

        AuthenticationException error = assertThrows(AuthenticationException.class,
                () -> service.login("Ana.Lopez", "wrong"));

        assertEquals("Credenciales invalidas", error.getMessage());
        // el intento ya quedo contado en beginAttempt (antes de verificar): un fallo no tiene que contarse de nuevo
        verify(loginAttemptService).beginAttempt("Ana.Lopez");
        verify(loginAttemptService, never()).recordSuccess(any());
        verifyNoInteractions(jwtService);
    }

    @Test
    void login_usernameInexistente_seTrataIgualQueUnPasswordIncorrecto_yTambienCuentaElFallo() {
        // DaoAuthenticationProvider convierte "usuario no existe" en el mismo BadCredentialsException.
        when(authenticationManager.authenticate(any())).thenThrow(new BadCredentialsException("x"));

        assertThrows(AuthenticationException.class, () -> service.login("No.Existe", "x"));

        verify(loginAttemptService).beginAttempt("No.Existe");
    }

    @Test
    void login_elFalloQueAlcanzaElLimite_siguePareciendoUnPasswordIncorrecto() {
        when(authenticationManager.authenticate(any())).thenThrow(new BadCredentialsException("x"));
        // El 3er intento se autoriza (beginAttempt vacio) pero es el que dispara el bloqueo.
        when(loginAttemptService.blockedUntil("Ana.Lopez"))
                .thenReturn(Optional.of(clock.instant().plus(Duration.ofMinutes(5))));

        // El 3er intento todavia es un 401; el bloqueo se nota recien en el siguiente.
        assertThrows(AuthenticationException.class, () -> service.login("Ana.Lopez", "wrong"));

        verify(loginAttemptService).beginAttempt("Ana.Lopez");
    }

    @Test
    void login_usuarioBloqueado_lanzaAccountLocked_sinMirarElPassword() {
        when(loginAttemptService.beginAttempt("Ana.Lopez"))
                .thenReturn(Optional.of(clock.instant().plus(Duration.ofMinutes(4).plusSeconds(30))));

        AccountLockedException error = assertThrows(AccountLockedException.class,
                () -> service.login("Ana.Lopez", "passwordCorrecto"));

        assertEquals(Duration.ofMinutes(4).plusSeconds(30), error.getRetryAfter());
        verifyNoInteractions(authenticationManager, jwtService);
        verify(loginAttemptService, never()).recordSuccess(any());
    }

    @Test
    void login_chequeaElBloqueoAntesDeAutenticar() {
        when(jwtService.issue(any())).thenReturn(token);

        service.login("Ana.Lopez", "secret");

        InOrder order = inOrder(loginAttemptService, authenticationManager);
        order.verify(loginAttemptService).beginAttempt("Ana.Lopez");
        order.verify(authenticationManager).authenticate(any());
    }

    @Test
    void login_conCamposEnBlanco_lanzaValidationExceptionYNoCuentaComoIntento() {
        assertThrows(ValidationException.class, () -> service.login("  ", "x"));
        assertThrows(ValidationException.class, () -> service.login("Ana.Lopez", ""));

        verifyNoInteractions(authenticationManager, loginAttemptService);
    }

    // --- issueToken ----------------------------------------------------------------------------

    @Test
    void issueToken_emiteUnTokenSinPedirCredenciales() {
        when(jwtService.issue("Ana.Lopez")).thenReturn(token);

        assertSame(token, service.issueToken("Ana.Lopez"));
        verifyNoInteractions(authenticationManager, loginAttemptService);
    }

    // --- changePassword ------------------------------------------------------------------------

    @Test
    void changePassword_conOldPasswordValido_guardaElNuevoHasheado() {
        User user = new User("Ana", "Lopez", "Ana.Lopez", "$2a$10$hashViejo", true);
        when(userDao.findByUsername("Ana.Lopez")).thenReturn(Optional.of(user));
        when(passwordEncoder.encode("newPw12345")).thenReturn("$2a$10$hashNuevo");

        service.changePassword("Ana.Lopez", "oldPw", "newPw12345");

        assertEquals("$2a$10$hashNuevo", user.getPassword(), "se guarda el hash, nunca el password en claro");
        verify(loginAttemptService).recordSuccess("Ana.Lopez");
    }

    @Test
    void changePassword_conOldPasswordInvalido_lanzaAuthenticationException_noTocaNadaYCuentaElFallo() {
        when(authenticationManager.authenticate(any())).thenThrow(new BadCredentialsException("x"));

        assertThrows(AuthenticationException.class,
                () -> service.changePassword("Ana.Lopez", "noEsLaVieja", "newPw12345"));

        verify(loginAttemptService).beginAttempt("Ana.Lopez");
        verify(loginAttemptService, never()).recordSuccess(any());
        verifyNoInteractions(userDao, passwordEncoder);
    }

    @Test
    void changePassword_usuarioBloqueado_lanzaAccountLocked_sinVerificarElPassword() {
        when(loginAttemptService.beginAttempt("Ana.Lopez"))
                .thenReturn(Optional.of(clock.instant().plus(Duration.ofMinutes(1))));

        assertThrows(AccountLockedException.class, () -> service.changePassword("Ana.Lopez", "oldPw", "newPw12345"));

        verifyNoInteractions(authenticationManager, userDao, passwordEncoder);
    }

    @Test
    void changePassword_conCamposEnBlanco_lanzaValidationException() {
        assertThrows(ValidationException.class, () -> service.changePassword("Ana.Lopez", "oldPw", "   "));
        assertThrows(ValidationException.class, () -> service.changePassword("Ana.Lopez", "", "newPw"));
        assertThrows(ValidationException.class, () -> service.changePassword(" ", "oldPw", "newPw"));

        verifyNoInteractions(authenticationManager);
    }

    @Test
    void changePassword_siElUsuarioDesapareceEntreLaVerificacionYElUpdate_lanzaEntityNotFound() {
        when(userDao.findByUsername("Ana.Lopez")).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class, () -> service.changePassword("Ana.Lopez", "oldPw", "newPw12345"));
    }
}
