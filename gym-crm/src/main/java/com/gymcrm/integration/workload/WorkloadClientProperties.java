package com.gymcrm.integration.workload;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * Configuracion del cliente de trainer-workload-service ({@code gymcrm.integration.workload.*}). Todo
 * tiene un valor por defecto razonable; las claves del token estan aparte, en {@link ServiceJwtProperties}.
 *
 * @param url            direccion base. Por defecto es el NOMBRE logico del servicio en Eureka, no un host:
 *                       el load balancer lo traduce a la direccion de una instancia viva
 * @param connectTimeout cuanto esperar para abrir la conexion. Si vence, el aviso seguro no llego
 * @param readTimeout    cuanto esperar la respuesta una vez enviado el aviso. Si vence, NO se sabe si se aplico
 * @param circuitBreaker cuando "abrir el circuito" (dejar de llamar) y cuando volver a probar
 */
@ConfigurationProperties(prefix = "gymcrm.integration.workload")
public record WorkloadClientProperties(
        @DefaultValue("http://trainer-workload-service") String url,
        @DefaultValue("1s") Duration connectTimeout,
        @DefaultValue("3s") Duration readTimeout,
        @DefaultValue CircuitBreakerSettings circuitBreaker) {

    /**
     * @param slidingWindowSize           cuantas llamadas recientes se miran para decidir
     * @param minimumNumberOfCalls        llamadas minimas en la ventana antes de poder abrir (evita abrir por 1 falla)
     * @param failureRateThreshold        porcentaje de fallas que abre el circuito
     * @param waitDurationInOpenState     cuanto se queda abierto (rechazando sin llamar) antes de probar de nuevo
     * @param permittedCallsInHalfOpenState llamadas de prueba que se dejan pasar al reintentar; si salen bien, se cierra
     */
    public record CircuitBreakerSettings(
            @DefaultValue("10") int slidingWindowSize,
            @DefaultValue("5") int minimumNumberOfCalls,
            @DefaultValue("50") float failureRateThreshold,
            @DefaultValue("10s") Duration waitDurationInOpenState,
            @DefaultValue("3") int permittedCallsInHalfOpenState) {
    }
}
