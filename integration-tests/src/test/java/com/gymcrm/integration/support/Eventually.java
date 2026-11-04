package com.gymcrm.integration.support;

import org.awaitility.core.ThrowingRunnable;

import java.time.Duration;

import static org.awaitility.Awaitility.await;

/**
 * Esperas con condicion y con tope. Entre servicios que hablan por una cola, lo que un servicio hace "ya" lo ve el otro
 * "enseguida": se espera a que ocurra, no un tiempo fijo, y si no ocurre en {@link #DEFAULT_TIMEOUT} falla mostrando la
 * ultima verificacion que no se cumplio.
 */
public final class Eventually {

    /** Alcanza para un reinicio de un servicio, los reintentos de un aviso y la reconexion a un broker que volvio. */
    public static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(60);

    private static final Duration POLL = Duration.ofMillis(250);

    private Eventually() {
    }

    /** Repite {@code check} hasta que no lance (ni un fallo de aserciones ni una excepcion) o venza el tiempo. */
    public static void within(Duration timeout, ThrowingRunnable check) {
        await().atMost(timeout).pollInterval(POLL).pollInSameThread().ignoreExceptions().untilAsserted(check);
    }

    public static void soon(ThrowingRunnable check) {
        within(DEFAULT_TIMEOUT, check);
    }
}
