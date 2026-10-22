package com.gymcrm.workload.web.logging;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.boot.autoconfigure.security.SecurityProperties;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Nivel 1 de logging (Task_Microservices, punto 8): le da a cada request un {@code transactionId} y lo
 * pone en el MDC de SLF4J, de modo que aparece solo en TODAS las lineas de log de ese hilo.
 *
 * <p><b>La diferencia con gym-crm:</b> aca el id NO se genera siempre. Si el request trae
 * {@code X-Transaction-Id}, se ADOPTA: asi quien consulta puede seguir su request en los logs con un solo {@code grep}.
 * Si no trae ninguno, se genera uno. (Los avisos de gym-crm ya no llegan por HTTP: viajan por la cola con el id como
 * propiedad del mensaje, y {@code WorkloadMessageListener} lo adopta con la misma regla.)</p>
 *
 * <p>Como el valor viene de afuera y termina escrito en los logs, solo se acepta si tiene la forma de un
 * identificador (letras, numeros y guiones, de 8 a 64 caracteres). Cualquier otra cosa, p. ej. saltos de
 * linea para falsificar lineas de log, se descarta y se genera uno propio.</p>
 *
 * <p>Corre ANTES que Spring Security (ver {@link #ORDER}): asi los 401 y 403 tambien llevan id y quedan en el log.</p>
 */
@Component
@Order(TransactionIdFilter.ORDER)
public class TransactionIdFilter extends OncePerRequestFilter {

    /** Antes de la cadena de Spring Security, que Boot registra en {@link SecurityProperties#DEFAULT_FILTER_ORDER}. */
    public static final int ORDER = SecurityProperties.DEFAULT_FILTER_ORDER - 2;

    public static final String TRANSACTION_ID_MDC_KEY = "transactionId";
    public static final String TRANSACTION_ID_HEADER = "X-Transaction-Id";

    private static final Pattern VALID_ID = Pattern.compile("[A-Za-z0-9-]{8,64}");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String transactionId = adoptOrGenerate(request.getHeader(TRANSACTION_ID_HEADER));
        MDC.put(TRANSACTION_ID_MDC_KEY, transactionId);
        response.setHeader(TRANSACTION_ID_HEADER, transactionId);
        try {
            filterChain.doFilter(request, response);
        } finally {
            MDC.remove(TRANSACTION_ID_MDC_KEY);
        }
    }

    public static String adoptOrGenerate(String incoming) {
        if (incoming != null && VALID_ID.matcher(incoming).matches()) {
            return incoming;
        }
        return UUID.randomUUID().toString();
    }
}
