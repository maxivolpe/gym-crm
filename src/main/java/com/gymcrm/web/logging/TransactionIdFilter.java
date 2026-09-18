package com.gymcrm.web.logging;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

/**
 * Nivel 1 de logging (Nota 17.1): genera un {@code transactionId} por request HTTP y lo pone en el
 * MDC de SLF4J. Al ser thread-local, aparece automaticamente en TODAS las lineas de log de ese
 * hilo durante la request (incluidas las de {@link com.gymcrm.aspect.LoggingAspect} en la capa de
 * servicio), sin tocar ese aspecto. Tambien se devuelve como cabecera {@code X-Transaction-Id}
 * para que el cliente pueda correlacionar su request con los logs del servidor.
 *
 * <p>{@code @Order(1)}: debe correr ANTES que {@link RequestResponseLoggingFilter} para que su
 * linea de log tambien lleve el id.</p>
 */
@Component
@Order(1)
public class TransactionIdFilter extends OncePerRequestFilter {

    public static final String TRANSACTION_ID_MDC_KEY = "transactionId";
    private static final String TRANSACTION_ID_HEADER = "X-Transaction-Id";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                     FilterChain filterChain) throws ServletException, IOException {
        String transactionId = UUID.randomUUID().toString();
        MDC.put(TRANSACTION_ID_MDC_KEY, transactionId);
        response.setHeader(TRANSACTION_ID_HEADER, transactionId);
        try {
            filterChain.doFilter(request, response);
        } finally {
            MDC.remove(TRANSACTION_ID_MDC_KEY);
        }
    }
}
