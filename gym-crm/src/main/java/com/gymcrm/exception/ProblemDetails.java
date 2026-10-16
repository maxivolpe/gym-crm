package com.gymcrm.exception;

import com.gymcrm.web.logging.TransactionIdFilter;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;

/**
 * Construye las respuestas de error de la API (RFC 9457/7807) en un solo lugar, con el
 * {@code transactionId} del request actual para poder correlacionarlas con los logs. Lo usan tanto
 * {@link GlobalExceptionHandler} (errores que ocurren dentro de Spring MVC) como los handlers de
 * Spring Security (401/403 que se resuelven en los filtros, ANTES de llegar a un controller), para
 * que el cliente reciba el mismo formato de error venga de donde venga.
 */
public final class ProblemDetails {

    private ProblemDetails() {
    }

    public static ProblemDetail of(HttpStatus status, String detail) {
        return withTransactionId(ProblemDetail.forStatusAndDetail(status, detail));
    }

    /** Agrega el {@code transactionId} del MDC, si el request tiene uno. Devuelve el mismo objeto. */
    public static ProblemDetail withTransactionId(ProblemDetail problemDetail) {
        String transactionId = MDC.get(TransactionIdFilter.TRANSACTION_ID_MDC_KEY);
        if (transactionId != null) {
            problemDetail.setProperty("transactionId", transactionId);
        }
        return problemDetail;
    }
}
