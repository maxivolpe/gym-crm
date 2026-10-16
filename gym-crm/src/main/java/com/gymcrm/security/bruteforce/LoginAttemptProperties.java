package com.gymcrm.security.bruteforce;

import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * Parametros del protector de fuerza bruta ({@code gymcrm.security.login-attempts.*}). Los valores
 * por defecto SON los del enunciado: 3 logins fallidos bloquean al usuario 5 minutos.
 *
 * @param maxFailedAttempts logins fallidos que disparan el bloqueo
 * @param lockDuration      cuanto dura el bloqueo; es tambien la ventana de olvido: pasado ese tiempo
 *                          sin nuevos fallos, el contador de un usuario vuelve a cero
 */
@Validated
@ConfigurationProperties(prefix = "gymcrm.security.login-attempts")
public record LoginAttemptProperties(
        @DefaultValue("3") @Min(1) int maxFailedAttempts,
        @DefaultValue("5m") Duration lockDuration) {

    public LoginAttemptProperties {
        if (lockDuration.isNegative() || lockDuration.isZero()) {
            throw new IllegalArgumentException("gymcrm.security.login-attempts.lock-duration debe ser positiva");
        }
    }
}
