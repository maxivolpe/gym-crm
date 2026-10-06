package com.gymcrm.service;

import com.gymcrm.dao.UserDao;
import com.gymcrm.domain.User;
import com.gymcrm.exception.AccountLockedException;
import com.gymcrm.exception.AuthenticationException;
import com.gymcrm.exception.EntityNotFoundException;
import com.gymcrm.security.bruteforce.LoginAttemptService;
import com.gymcrm.security.jwt.IssuedToken;
import com.gymcrm.security.jwt.JwtService;
import com.gymcrm.util.Validations;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * Login y cambio de password sobre Spring Security: el password se verifica con el
 * {@link AuthenticationManager} (que compara contra el hash BCrypt), nunca con {@code equals}, y el
 * protector de fuerza bruta envuelve esa verificacion.
 *
 * <p>Orden de {@link #verifyCredentials}: (1) en una sola operacion atomica, si el username esta bloqueado
 * se rechaza SIN mirar el password -si no, el bloqueo no frenaria nada: el atacante seguiria probando y se
 * enteraria cuando acierta- y si no lo esta se cuenta este intento; (2) se autentica; (3) un acierto borra el
 * contador (un fallo ya quedo contado en el paso 1: ver {@link LoginAttemptService} para el por que). Todo se hace por el
 * username que se intento, exista o no, para que bloqueo y respuestas sean identicos para ambos casos.</p>
 *
 * <p>Los fallos se cuentan en memoria y no en la base a proposito: {@link #changePassword} corre dentro de
 * una transaccion que se revierte cuando lanza la excepcion de "credenciales invalidas", y un contador en
 * la base se revertiria con ella.</p>
 *
 * <p>{@link #login} NO es transaccional: no escribe nada, y una transaccion (aun de solo lectura) tendria
 * retenida una conexion del pool durante todo el calculo de BCrypt (decenas de milisegundos de CPU), con lo
 * que el pool, y no la CPU, limitaria cuantos logins simultaneos se atienden. La unica consulta
 * ({@code loadUserByUsername}) se ejecuta suelta y libera la conexion al terminar.</p>
 */
@Service
public class AuthenticationServiceImpl implements AuthenticationService {

    private static final Logger log = LoggerFactory.getLogger(AuthenticationServiceImpl.class);

    private final AuthenticationManager authenticationManager;
    private final LoginAttemptService loginAttemptService;
    private final JwtService jwtService;
    private final UserDao userDao;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    public AuthenticationServiceImpl(AuthenticationManager authenticationManager,
                                     LoginAttemptService loginAttemptService, JwtService jwtService,
                                     UserDao userDao, PasswordEncoder passwordEncoder, Clock clock) {
        this.authenticationManager = authenticationManager;
        this.loginAttemptService = loginAttemptService;
        this.jwtService = jwtService;
        this.userDao = userDao;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
    }

    @Override
    public IssuedToken login(String username, String password) {
        Validations.requireText(username, "username");
        Validations.requireText(password, "password");

        verifyCredentials(username, password);
        IssuedToken token = jwtService.issue(username);
        log.info("Login exitoso: username={}", username);
        return token;
    }

    @Override
    public IssuedToken issueToken(String username) {
        return jwtService.issue(username);
    }

    @Override
    @Transactional
    public void changePassword(String username, String oldPassword, String newPassword) {
        Validations.requireText(username, "username");
        Validations.requireText(oldPassword, "oldPassword");
        Validations.requireText(newPassword, "newPassword");

        verifyCredentials(username, oldPassword);
        // verifyCredentials ya cargo a este User en la transaccion read-write de este metodo: la
        // entidad esta GESTIONADA y el cambio se persiste por dirty-checking al hacer commit.
        User user = userDao.findByUsername(username)
                .orElseThrow(() -> new EntityNotFoundException("No existe el usuario " + username));
        user.setPassword(passwordEncoder.encode(newPassword));
        log.info("Password cambiada: username={}", username);
    }

    private void verifyCredentials(String username, String password) {
        // Chequear el bloqueo y contar este intento es UNA operacion atomica y va ANTES de verificar el
        // password: ver LoginAttemptService (si no, los requests en paralelo esquivan el limite).
        loginAttemptService.beginAttempt(username).ifPresent(until -> {
            log.warn("Intento rechazado: username={} esta bloqueado hasta {}", username, until);
            throw new AccountLockedException(
                    "Demasiados intentos fallidos: el usuario esta bloqueado temporalmente",
                    Duration.between(clock.instant(), until));
        });

        try {
            authenticationManager.authenticate(UsernamePasswordAuthenticationToken.unauthenticated(username, password));
        } catch (BadCredentialsException e) {
            Instant blockedUntil = loginAttemptService.blockedUntil(username).orElse(null);
            if (blockedUntil != null) {
                log.warn("Credenciales invalidas: username={} queda bloqueado hasta {}", username, blockedUntil);
            } else {
                log.warn("Credenciales invalidas: username={}", username);
            }
            // Mensaje generico: no distingue "usuario inexistente" de "password incorrecto".
            throw new AuthenticationException("Credenciales invalidas");
        }
        loginAttemptService.recordSuccess(username);
    }
}
