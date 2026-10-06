package com.gymcrm.exception;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AccountLockedExceptionTest {

    @Test
    void retryAfterSeconds_exacto_seDevuelveTalCual() {
        assertEquals(300, new AccountLockedException("x", Duration.ofMinutes(5)).retryAfterSeconds());
    }

    @Test
    void retryAfterSeconds_conFraccion_redondeaHaciaArribaParaNoHacerReintentarAntesDeTiempo() {
        assertEquals(5, new AccountLockedException("x", Duration.ofMillis(4_001)).retryAfterSeconds());
    }

    @Test
    void retryAfterSeconds_nuncaEsMenorQueUno() {
        assertEquals(1, new AccountLockedException("x", Duration.ZERO).retryAfterSeconds());
        assertEquals(1, new AccountLockedException("x", Duration.ofMillis(-5)).retryAfterSeconds());
    }

    @Test
    void getRetryAfter_devuelveLaDuracionOriginal() {
        assertEquals(Duration.ofSeconds(42), new AccountLockedException("x", Duration.ofSeconds(42)).getRetryAfter());
    }
}
