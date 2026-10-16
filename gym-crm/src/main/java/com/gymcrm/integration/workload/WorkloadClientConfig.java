package com.gymcrm.integration.workload;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.micrometer.tagged.TaggedCircuitBreakerMetrics;
import io.micrometer.core.instrument.binder.MeterBinder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.web.client.RestClientBuilderConfigurer;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;

/**
 * Arma el cliente HTTP real (solo si la integracion esta habilitada): el {@code RestClient} con load balancer
 * y timeouts, el circuit breaker y sus metricas.
 */
@Configuration
@ConditionalOnProperty(prefix = "gymcrm.integration.workload", name = "enabled", havingValue = "true",
        matchIfMissing = true)
public class WorkloadClientConfig {

    /** Nombre con el que el circuit breaker aparece en los logs y en las metricas. */
    public static final String CIRCUIT_BREAKER_NAME = "trainer-workload-service";

    private static final Logger log = LoggerFactory.getLogger(WorkloadClientConfig.class);

    /**
     * Builder cuyas llamadas pasan por el load balancer de Spring Cloud: una URL como
     * {@code http://trainer-workload-service} se traduce a la direccion de una instancia que Eureka tiene
     * registrada. Parte del configurador de Boot, para conservar su ObjectMapper y sus conversores JSON.
     */
    @Bean
    @LoadBalanced
    public RestClient.Builder workloadRestClientBuilder(RestClientBuilderConfigurer configurer) {
        return configurer.configure(RestClient.builder());
    }

    @Bean
    public RestClient workloadRestClient(@LoadBalanced RestClient.Builder builder, WorkloadClientProperties properties) {
        return builder.baseUrl(properties.url()).requestFactory(requestFactory(properties)).build();
    }

    /** Fabrica de requests con los dos timeouts. Aparte para que los tests armen el cliente exactamente igual. */
    static JdkClientHttpRequestFactory requestFactory(WorkloadClientProperties properties) {
        // HTTP/1.1 explicito: evita el intento de "upgrade" a HTTP/2 por defecto del cliente de la JDK, que no
        // aporta nada contra Tomcat y complica el diagnostico.
        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(properties.connectTimeout())
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(properties.readTimeout());
        return requestFactory;
    }

    @Bean
    public CircuitBreakerRegistry workloadCircuitBreakerRegistry(WorkloadClientProperties properties) {
        WorkloadClientProperties.CircuitBreakerSettings settings = properties.circuitBreaker();
        CircuitBreakerConfig config = CircuitBreakerConfig.custom()
                .slidingWindowType(CircuitBreakerConfig.SlidingWindowType.COUNT_BASED)
                .slidingWindowSize(settings.slidingWindowSize())
                .minimumNumberOfCalls(settings.minimumNumberOfCalls())
                .failureRateThreshold(settings.failureRateThreshold())
                .waitDurationInOpenState(settings.waitDurationInOpenState())
                .permittedNumberOfCallsInHalfOpenState(settings.permittedCallsInHalfOpenState())
                // Pasa a "half-open" solo, al cumplirse la espera, sin esperar a que llegue otra llamada.
                .automaticTransitionFromOpenToHalfOpenEnabled(true)
                .recordException(WorkloadClientConfig::countsAsFailure)
                .build();
        return CircuitBreakerRegistry.of(config);
    }

    @Bean
    public CircuitBreaker workloadCircuitBreaker(CircuitBreakerRegistry registry) {
        CircuitBreaker circuitBreaker = registry.circuitBreaker(CIRCUIT_BREAKER_NAME);
        circuitBreaker.getEventPublisher()
                .onStateTransition(event -> log.warn("Circuit breaker '{}': {}",
                        event.getCircuitBreakerName(), event.getStateTransition()))
                .onCallNotPermitted(event -> log.debug("Circuit breaker '{}' abierto: llamada rechazada sin intentar",
                        event.getCircuitBreakerName()));
        return circuitBreaker;
    }

    /** Publica el estado del circuito y sus llamadas en /actuator/prometheus (resilience4j_circuitbreaker_*). */
    @Bean
    public MeterBinder workloadCircuitBreakerMetrics(CircuitBreakerRegistry registry) {
        return TaggedCircuitBreakerMetrics.ofCircuitBreakerRegistry(registry);
    }

    @Bean
    public TrainerWorkloadClient trainerWorkloadClient(RestClient workloadRestClient,
                                                      CircuitBreaker workloadCircuitBreaker,
                                                      ServiceTokenIssuer tokenIssuer) {
        return new HttpTrainerWorkloadClient(workloadRestClient, workloadCircuitBreaker, tokenIssuer);
    }

    /**
     * Que cuenta como falla para el circuito: no disponible, sin respuesta a tiempo, o un 5xx. Un 4xx
     * (el servicio esta vivo, el problema es del aviso o del token) no cuenta.
     */
    static boolean countsAsFailure(Throwable error) {
        return error instanceof WorkloadUnavailableException
                || error instanceof WorkloadTimeoutException
                || (error instanceof WorkloadRejectedException rejected && rejected.remoteStatus() >= 500);
    }
}
