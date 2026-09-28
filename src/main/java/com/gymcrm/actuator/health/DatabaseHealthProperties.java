package com.gymcrm.actuator.health;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * Umbrales de {@link DatabaseLatencyHealthIndicator}, tipados y con valor por defecto. Cada entorno
 * los ajusta en su application-{perfil}.properties (prod es el mas exigente).
 *
 * @param maxLatency por encima de esta latencia la base se reporta DEGRADED en vez de UP
 * @param timeout    cuanto se espera la validacion de la conexion antes de reportar DOWN
 */
@ConfigurationProperties(prefix = "gymcrm.health.database")
public record DatabaseHealthProperties(
        @DefaultValue("500ms") Duration maxLatency,
        @DefaultValue("2s") Duration timeout) {
}
