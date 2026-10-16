package com.gymcrm.security.bruteforce;

import com.gymcrm.support.MutableClock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Las reglas del enunciado: 3 logins fallidos bloquean al usuario 5 minutos. El reloj es falso: nadie espera.
 * Cada {@code beginAttempt} cuenta un intento ANTES de verificar el password; los tests que no llaman a
 * {@code recordSuccess} representan intentos que fallaron.
 */
class InMemoryLoginAttemptServiceTest {

    private static final Duration LOCK = Duration.ofMinutes(5);

    private MutableClock clock;
    private InMemoryLoginAttemptService service;

    @BeforeEach
    void setUp() {
        clock = MutableClock.startingAt2026();
        service = new InMemoryLoginAttemptService(new LoginAttemptProperties(3, LOCK), clock);
    }

    private void fail(String username, int times) {
        for (int i = 0; i < times; i++) {
            service.beginAttempt(username);
        }
    }

    @Test
    void sinFallos_noEstaBloqueado() {
        assertTrue(service.blockedUntil("Ana.Lopez").isEmpty());
    }

    @Test
    void dosFallos_todaviaNoBloquean() {
        fail("Ana.Lopez", 2);

        assertTrue(service.blockedUntil("Ana.Lopez").isEmpty());
    }

    @Test
    void tresFallos_bloqueanPorCincoMinutos() {
        fail("Ana.Lopez", 3);

        assertEquals(Optional.of(clock.instant().plus(LOCK)), service.blockedUntil("Ana.Lopez"));
    }

    @Test
    void elBloqueoDuraExactamenteCincoMinutos() {
        fail("Ana.Lopez", 3);

        clock.advance(Duration.ofMinutes(4).plusSeconds(59));
        assertTrue(service.blockedUntil("Ana.Lopez").isPresent(), "a 4:59 sigue bloqueado");

        clock.advance(Duration.ofSeconds(1));
        assertTrue(service.blockedUntil("Ana.Lopez").isEmpty(), "a los 5:00 ya puede intentar");
    }

    @Test
    void despuesDelBloqueo_elContadorEmpiezaDeCero() {
        fail("Ana.Lopez", 3);
        clock.advance(LOCK);

        fail("Ana.Lopez", 2);
        assertTrue(service.blockedUntil("Ana.Lopez").isEmpty(), "tras desbloquearse hacen falta 3 fallos nuevos");

        fail("Ana.Lopez", 1);
        assertTrue(service.blockedUntil("Ana.Lopez").isPresent());
    }

    @Test
    void unLoginExitoso_borraLosFallosAcumulados() {
        fail("Ana.Lopez", 2);

        service.recordSuccess("Ana.Lopez");
        fail("Ana.Lopez", 2);

        assertTrue(service.blockedUntil("Ana.Lopez").isEmpty());
    }

    @Test
    void fallosAdicionalesMientrasEstaBloqueado_noExtiendenElBloqueo() {
        fail("Ana.Lopez", 3);
        Instant originalEnd = service.blockedUntil("Ana.Lopez").orElseThrow();

        clock.advance(Duration.ofMinutes(2));
        fail("Ana.Lopez", 5);

        assertEquals(originalEnd, service.blockedUntil("Ana.Lopez").orElseThrow());
    }

    @Test
    void losFallosViejosSeOlvidan_noAcumulanParaSiempre() {
        fail("Ana.Lopez", 2);
        clock.advance(LOCK.plusSeconds(1));

        fail("Ana.Lopez", 1);

        assertTrue(service.blockedUntil("Ana.Lopez").isEmpty(), "2 fallos de hace 5 minutos no suman al nuevo");
    }

    @Test
    void cadaUsernameTieneSuPropioContador() {
        fail("Ana.Lopez", 3);

        assertTrue(service.blockedUntil("Ana.Lopez").isPresent());
        assertTrue(service.blockedUntil("Carlos.Diaz").isEmpty());
    }

    @Test
    void tambienBloqueaUsernamesInexistentes_paraNoRevelarCualesExisten() {
        fail("No.Existe", 3);

        assertTrue(service.blockedUntil("No.Existe").isPresent());
    }

    @Test
    void respetaElLimiteConfigurado() {
        InMemoryLoginAttemptService strict = new InMemoryLoginAttemptService(
                new LoginAttemptProperties(1, Duration.ofSeconds(30)), clock);

        strict.beginAttempt("Ana.Lopez");

        assertEquals(Optional.of(clock.instant().plusSeconds(30)), strict.blockedUntil("Ana.Lopez"));
    }

    @Test
    void conMuchosUsernames_sePurgaLaMemoria_sinPerderLosBloqueosVigentes() {
        for (int i = 0; i < 1_001; i++) {
            service.beginAttempt("viejo-" + i);
        }
        clock.advance(Duration.ofMinutes(4));
        fail("Bloqueada", 3);
        clock.advance(Duration.ofSeconds(70)); // los "viejo-*" ya cumplieron la ventana de 5 min; "Bloqueada" sigue bloqueada

        // Un fallo mas con la tabla por encima del umbral dispara el barrido de entradas caducadas.
        service.beginAttempt("detonante");

        assertTrue(service.blockedUntil("Bloqueada").isPresent(), "el bloqueo vigente sobrevive al barrido");
        assertTrue(service.blockedUntil("viejo-0").isEmpty());
    }

    @Test
    void beginAttempt_autorizaLosPrimerosTresIntentos_yBloqueaDesdeElCuarto() {
        assertTrue(service.beginAttempt("Ana.Lopez").isEmpty());
        assertTrue(service.beginAttempt("Ana.Lopez").isEmpty());
        assertTrue(service.beginAttempt("Ana.Lopez").isEmpty(), "el 3er intento todavia se autoriza (es el que dispara el bloqueo)");

        assertEquals(Optional.of(clock.instant().plus(LOCK)), service.beginAttempt("Ana.Lopez"));
    }

    @Test
    void beginAttempt_conUnLoginExitosoEnElMedio_noBloquea() {
        service.beginAttempt("Ana.Lopez");
        service.beginAttempt("Ana.Lopez");
        service.beginAttempt("Ana.Lopez");   // el 3ro dispara el bloqueo...
        service.recordSuccess("Ana.Lopez");  // ...pero su password era correcto: se borra todo

        assertTrue(service.blockedUntil("Ana.Lopez").isEmpty());
        assertTrue(service.beginAttempt("Ana.Lopez").isEmpty());
    }

    @Test
    void conIntentosSimultaneos_soloLosPrimerosTresSeAutorizan_elLimiteNoSeEsquivaEnParalelo() throws Exception {
        int threads = 64;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger authorized = new AtomicInteger();
        try {
            for (int i = 0; i < threads; i++) {
                pool.submit(() -> {
                    start.await();
                    if (service.beginAttempt("Ana.Lopez").isEmpty()) {
                        authorized.incrementAndGet();
                    }
                    return null;
                });
            }
            start.countDown();
            pool.shutdown();
            assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));
        } finally {
            pool.shutdownNow();
        }

        assertEquals(3, authorized.get(), "de 64 intentos simultaneos solo 3 pueden llegar a verificar un password");
    }

    @Test
    void laConfiguracionRechazaUnaDuracionDeBloqueoNoPositiva() {
        assertThrows(IllegalArgumentException.class, () -> new LoginAttemptProperties(3, Duration.ZERO));
        assertThrows(IllegalArgumentException.class, () -> new LoginAttemptProperties(3, Duration.ofMinutes(-5)));
    }
}
