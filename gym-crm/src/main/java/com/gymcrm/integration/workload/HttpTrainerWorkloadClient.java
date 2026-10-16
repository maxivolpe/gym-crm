package com.gymcrm.integration.workload;

import com.gymcrm.web.logging.TransactionIdFilter;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpTimeoutException;

/**
 * Entrega los avisos a trainer-workload-service por HTTP: {@code POST /api/trainer-workloads} con un token
 * Bearer de servicio, protegido por un circuit breaker y con timeouts de conexion y de lectura.
 *
 * <p><b>Que cuenta como falla para el circuit breaker</b>: que el servicio no este disponible, que no responda
 * a tiempo o que conteste 5xx. Un 4xx NO cuenta: significa que el servicio esta vivo y respondiendo (el
 * problema es del aviso o del token, y abrir el circuito no lo arreglaria). Cuando el circuito esta abierto
 * las llamadas fallan al instante, sin esperar el timeout, y se vuelve a probar solo despues de un rato.</p>
 *
 * <p><b>Sin reintentos automaticos, a proposito</b>: el POST no es idempotente. Si un timeout se reintentara y
 * el primer intento si se habia aplicado, las horas se contarian dos veces.</p>
 */
public class HttpTrainerWorkloadClient implements TrainerWorkloadClient {

    static final String PATH = "/api/trainer-workloads";

    private static final Logger log = LoggerFactory.getLogger(HttpTrainerWorkloadClient.class);

    private final RestClient restClient;
    private final CircuitBreaker circuitBreaker;
    private final ServiceTokenIssuer tokenIssuer;

    public HttpTrainerWorkloadClient(RestClient restClient, CircuitBreaker circuitBreaker,
                                     ServiceTokenIssuer tokenIssuer) {
        this.restClient = restClient;
        this.circuitBreaker = circuitBreaker;
        this.tokenIssuer = tokenIssuer;
    }

    @Override
    public void send(WorkloadNotice notice) {
        try {
            circuitBreaker.executeRunnable(() -> post(notice));
        } catch (CallNotPermittedException circuitOpen) {
            throw new WorkloadUnavailableException("El circuito hacia trainer-workload-service esta abierto: "
                    + "se rechaza la llamada sin intentarla", circuitOpen);
        }
        log.info("Aviso entregado a trainer-workload-service: {} de {} ({} min el {})", notice.action(),
                notice.trainerUsername(), notice.durationMinutes(), notice.trainingDate());
    }

    private void post(WorkloadNotice notice) {
        String transactionId = MDC.get(TransactionIdFilter.TRANSACTION_ID_MDC_KEY);
        try {
            restClient.post()
                    .uri(PATH)
                    .headers(headers -> {
                        // Un token nuevo por intento: vive 2 minutos y no se guarda en ningun lado.
                        headers.setBearerAuth(tokenIssuer.issue(ServiceTokenIssuer.SCOPE_WORKLOAD_WRITE));
                        if (transactionId != null) {
                            headers.set(TransactionIdFilter.TRANSACTION_ID_HEADER, transactionId);
                        }
                    })
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(WorkloadRequest.from(notice))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException answered) {
            throw rejectedOrUnavailable(answered);
        } catch (ResourceAccessException io) {
            throw fromIo(io);
        } catch (IllegalStateException loadBalancer) {
            // El load balancer lanza "No instances available for <servicio>" cuando Eureka no tiene ninguna.
            if (loadBalancer.getMessage() != null && loadBalancer.getMessage().startsWith("No instances available")) {
                throw new WorkloadUnavailableException(
                        "No hay ninguna instancia de trainer-workload-service registrada", loadBalancer);
            }
            throw loadBalancer;
        }
    }

    /** El servicio respondio con un error HTTP: 503 = ocupado y no lo aplico; cualquier otro = rechazo. */
    private static WorkloadServiceException rejectedOrUnavailable(RestClientResponseException answered) {
        int status = answered.getStatusCode().value();
        if (status == HttpStatus.SERVICE_UNAVAILABLE.value()) {
            return new WorkloadUnavailableException("trainer-workload-service respondio 503 (ocupado)", answered);
        }
        return new WorkloadRejectedException(status, "trainer-workload-service rechazo el aviso con HTTP " + status,
                answered);
    }

    /**
     * Distingue los errores de red por lo que se sabe del resultado. Si ni siquiera se logro conectar, el
     * aviso no llego (no disponible). Cualquier otro corte, incluido el timeout de lectura, es ambiguo.
     */
    private static WorkloadServiceException fromIo(ResourceAccessException io) {
        if (causedBy(io, ConnectException.class, HttpConnectTimeoutException.class, UnknownHostException.class,
                NoRouteToHostException.class)) {
            return new WorkloadUnavailableException("No se pudo conectar con trainer-workload-service", io);
        }
        if (causedBy(io, HttpTimeoutException.class, SocketTimeoutException.class)) {
            return new WorkloadTimeoutException("trainer-workload-service no respondio dentro del tiempo "
                    + "limite: no se sabe si aplico el aviso", io);
        }
        return new WorkloadTimeoutException("Se corto la comunicacion con trainer-workload-service: no se sabe "
                + "si aplico el aviso", io);
    }

    @SafeVarargs
    private static boolean causedBy(Throwable error, Class<? extends Throwable>... types) {
        for (Throwable current = error; current != null; current = current.getCause()) {
            for (Class<? extends Throwable> type : types) {
                if (type.isInstance(current)) {
                    return true;
                }
            }
            if (current.getCause() == current) {
                break;
            }
        }
        return false;
    }
}
