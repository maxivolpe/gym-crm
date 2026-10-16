package com.gymcrm.security.jwt;

import com.gymcrm.support.MutableClock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InMemoryRevokedTokenStoreTest {

    private MutableClock clock;
    private InMemoryRevokedTokenStore store;

    @BeforeEach
    void setUp() {
        clock = MutableClock.startingAt2026();
        store = new InMemoryRevokedTokenStore(clock);
    }

    @Test
    void tokenNoRevocado_noEstaRevocado() {
        assertFalse(store.isRevoked("jti-desconocido"));
    }

    @Test
    void tokenRevocado_estaRevocado_yLosOtrosNo() {
        store.revoke("jti-1", clock.instant().plus(Duration.ofMinutes(30)));

        assertTrue(store.isRevoked("jti-1"));
        assertFalse(store.isRevoked("jti-2"));
    }

    @Test
    void revocarDosVeces_esIdempotente() {
        store.revoke("jti-1", clock.instant().plus(Duration.ofMinutes(30)));
        store.revoke("jti-1", clock.instant().plus(Duration.ofMinutes(30)));

        assertTrue(store.isRevoked("jti-1"));
    }

    @Test
    void pasadoElVencimientoDelToken_yaNoHaceFaltaRecordarlo() {
        store.revoke("jti-1", clock.instant().plus(Duration.ofMinutes(30)));

        clock.advance(Duration.ofMinutes(30));

        assertFalse(store.isRevoked("jti-1"), "un token vencido lo rechaza el JWT por su exp, no esta lista");
    }

    @Test
    void conMuchasEntradas_seBarrenLasVencidas_sinPerderLasVigentes() {
        for (int i = 0; i < 1_001; i++) {
            store.revoke("viejo-" + i, clock.instant().plus(Duration.ofMinutes(1)));
        }
        clock.advance(Duration.ofMinutes(2));

        store.revoke("vigente", clock.instant().plus(Duration.ofMinutes(30)));
        // El barrido corre al revocar con mas de 1000 entradas: hay que volver a superar el umbral.
        for (int i = 0; i < 1_001; i++) {
            store.revoke("vigente-" + i, clock.instant().plus(Duration.ofMinutes(30)));
        }

        assertTrue(store.isRevoked("vigente"));
        assertTrue(store.isRevoked("vigente-1000"));
        assertFalse(store.isRevoked("viejo-0"));
    }
}
