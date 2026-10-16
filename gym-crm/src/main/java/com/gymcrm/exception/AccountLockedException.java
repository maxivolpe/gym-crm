package com.gymcrm.exception;

import java.time.Duration;

/**
 * El usuario esta bloqueado temporalmente por el protector de fuerza bruta (3 logins fallidos ->
 * 5 minutos). Es distinto de {@link AuthenticationException}: aca no se llego a mirar el password,
 * el intento se rechaza de entrada, y el cliente necesita saber CUANTO esperar (HTTP 429 con
 * {@code Retry-After}, via {@code GlobalExceptionHandler}).
 */
public class AccountLockedException extends RuntimeException {

    private final Duration retryAfter;

    public AccountLockedException(String message, Duration retryAfter) {
        super(message);
        this.retryAfter = retryAfter;
    }

    public Duration getRetryAfter() {
        return retryAfter;
    }

    /** Segundos para la cabecera {@code Retry-After}: redondeado hacia arriba y nunca menos de 1. */
    public long retryAfterSeconds() {
        long seconds = retryAfter.getSeconds() + (retryAfter.getNano() > 0 ? 1 : 0);
        return Math.max(1, seconds);
    }
}
