package com.gymcrm.security;

import com.gymcrm.dao.UserDao;
import com.gymcrm.exception.AccountLockedException;
import com.gymcrm.exception.AuthenticationException;
import com.gymcrm.security.bruteforce.InMemoryLoginAttemptService;
import com.gymcrm.security.bruteforce.LoginAttemptProperties;
import com.gymcrm.security.jwt.JwtService;
import com.gymcrm.service.AuthenticationServiceImpl;
import com.gymcrm.support.MutableClock;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

/**
 * El limite de 3 intentos tiene que sostenerse tambien con requests EN PARALELO. Verificar un password
 * (BCrypt) tarda decenas de milisegundos: si el servicio chequeara el bloqueo, despues verificara y
 * recien al final registrara el fallo, todos los requests simultaneos pasarian el chequeo antes de que
 * el primero registre algo, y un atacante probaria N passwords a la vez en vez de 3.
 */
class BruteForceConcurrencyTest {

    private static final int PARALLEL_ATTEMPTS = 24;

    @Test
    void conVeinticuatroIntentosSimultaneos_soloTresLlegaranAVerificarElPassword() throws Exception {
        MutableClock clock = MutableClock.startingAt2026();
        InMemoryLoginAttemptService attempts = new InMemoryLoginAttemptService(
                new LoginAttemptProperties(3, Duration.ofMinutes(5)), clock);

        AtomicInteger passwordsVerified = new AtomicInteger();
        CountDownLatch allInside = new CountDownLatch(PARALLEL_ATTEMPTS);
        AuthenticationManager slowBcrypt = authentication -> {
            passwordsVerified.incrementAndGet();
            // Simula el costo de BCrypt y deja que los demas requests lleguen mientras este verifica.
            allInside.countDown();
            try {
                allInside.await(300, TimeUnit.MILLISECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            throw new BadCredentialsException("password incorrecto");
        };
        AuthenticationServiceImpl service = new AuthenticationServiceImpl(slowBcrypt, attempts, mock(JwtService.class),
                mock(UserDao.class), mock(PasswordEncoder.class), clock);

        ExecutorService pool = Executors.newFixedThreadPool(PARALLEL_ATTEMPTS);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<String>> results = new ArrayList<>();
        try {
            for (int i = 0; i < PARALLEL_ATTEMPTS; i++) {
                Callable<String> attempt = () -> {
                    start.await();
                    try {
                        service.login("Ana.Lopez", "adivinando");
                        return "OK";
                    } catch (AuthenticationException e) {
                        return "401";
                    } catch (AccountLockedException e) {
                        return "429";
                    }
                };
                results.add(pool.submit(attempt));
            }
            start.countDown();
            int unauthorized = 0;
            int locked = 0;
            for (Future<String> result : results) {
                switch (result.get(10, TimeUnit.SECONDS)) {
                    case "401" -> unauthorized++;
                    case "429" -> locked++;
                    default -> throw new AssertionError("un login con password incorrecto no puede tener exito");
                }
            }

            assertEquals(3, passwordsVerified.get(), "solo 3 passwords pueden llegar a probarse: el limite no se puede esquivar en paralelo");
            assertEquals(3, unauthorized);
            assertEquals(PARALLEL_ATTEMPTS - 3, locked);
        } finally {
            pool.shutdownNow();
        }
    }
}
