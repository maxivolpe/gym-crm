package com.gymcrm.security.bruteforce;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicReference;

/**
 * {@link LoginAttemptService} en memoria, seguro para uso concurrente: "esta bloqueado?" y "cuento este
 * intento" son UN solo {@link ConcurrentMap#compute} atomico por username, asi que ni dos intentos
 * simultaneos se pisan ni pueden esquivar el limite (ver {@link LoginAttemptService}).
 *
 * <p>Limitaciones, a proposito: el estado es de UNA instancia y se pierde al reiniciar (un reinicio
 * levanta los bloqueos). Para varias instancias se reemplaza por una implementacion compartida
 * (Redis, o columnas en {@code users} con una transaccion {@code REQUIRES_NEW}: el intento debe
 * persistir aunque la transaccion del login haga rollback). La memoria esta acotada: un intento
 * "caduca" a los {@code lockDuration} sin repetirse y, pasado un umbral de entradas, se barren las
 * caducadas. Un intento cuenta aunque despues falle por un error interno (p. ej. la base caida): es lo
 * conservador frente a un atacante.</p>
 *
 * <p>Tomar el reloj por constructor permite probar el bloqueo de 5 minutos con un reloj falso, sin
 * esperar.</p>
 */
@Component
public class InMemoryLoginAttemptService implements LoginAttemptService {

    private static final int PURGE_THRESHOLD = 1_000;

    private final ConcurrentMap<String, Attempts> attempts = new ConcurrentHashMap<>();
    private final LoginAttemptProperties properties;
    private final Clock clock;

    public InMemoryLoginAttemptService(LoginAttemptProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    public Optional<Instant> beginAttempt(String username) {
        Instant now = clock.instant();
        AtomicReference<Instant> blockedUntil = new AtomicReference<>();
        attempts.compute(username, (name, current) -> {
            if (current != null && current.isLockedAt(now)) {
                blockedUntil.set(current.lockedUntil());
                return current;
            }
            return countAttempt(current, now);
        });
        if (attempts.size() > PURGE_THRESHOLD) {
            attempts.values().removeIf(entry -> entry.isStaleAt(now, properties.lockDuration()));
        }
        return Optional.ofNullable(blockedUntil.get());
    }

    @Override
    public Optional<Instant> blockedUntil(String username) {
        Attempts current = attempts.get(username);
        if (current != null && current.isLockedAt(clock.instant())) {
            return Optional.of(current.lockedUntil());
        }
        return Optional.empty();
    }

    @Override
    public void recordSuccess(String username) {
        attempts.remove(username);
    }

    private Attempts countAttempt(Attempts current, Instant now) {
        int count = current == null || current.isStaleAt(now, properties.lockDuration()) ? 1 : current.count() + 1;
        Instant lockedUntil = count >= properties.maxFailedAttempts() ? now.plus(properties.lockDuration()) : null;
        return new Attempts(count, now, lockedUntil);
    }

    /** Estado de un username: intentos acumulados, cuando fue el ultimo y, si llego al limite, hasta cuando esta bloqueado. */
    private record Attempts(int count, Instant lastAttemptAt, Instant lockedUntil) {

        boolean isLockedAt(Instant now) {
            return lockedUntil != null && lockedUntil.isAfter(now);
        }

        /** Sin bloqueo vigente y con el ultimo intento mas viejo que la ventana: ya no cuenta. */
        boolean isStaleAt(Instant now, Duration window) {
            return !isLockedAt(now) && !lastAttemptAt.plus(window).isAfter(now);
        }
    }
}
