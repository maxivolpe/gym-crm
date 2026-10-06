package com.gymcrm.security.jwt;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * {@link RevokedTokenStore} en memoria. Es correcto para UNA instancia de la app: la lista se
 * pierde al reiniciar (un token revocado volveria a ser valido hasta su {@code exp}) y no se
 * comparte entre instancias. Para varias instancias o reinicios sin perdida se reemplaza por una
 * implementacion sobre Redis o la base, sin tocar al resto: todos dependen de la interfaz.
 *
 * <p>No crece sin limite: cada entrada se descarta sola cuando su token vence. La limpieza es
 * oportunista (corre al revocar, cuando hay muchas entradas) y no necesita un hilo aparte.</p>
 */
@Component
public class InMemoryRevokedTokenStore implements RevokedTokenStore {

    private static final int PURGE_THRESHOLD = 1_000;

    private final ConcurrentMap<String, Instant> revokedUntil = new ConcurrentHashMap<>();
    private final Clock clock;

    public InMemoryRevokedTokenStore(Clock clock) {
        this.clock = clock;
    }

    @Override
    public void revoke(String tokenId, Instant expiresAt) {
        revokedUntil.put(tokenId, expiresAt);
        if (revokedUntil.size() > PURGE_THRESHOLD) {
            Instant now = clock.instant();
            revokedUntil.values().removeIf(expiry -> !expiry.isAfter(now));
        }
    }

    @Override
    public boolean isRevoked(String tokenId) {
        Instant expiry = revokedUntil.get(tokenId);
        return expiry != null && expiry.isAfter(clock.instant());
    }
}
