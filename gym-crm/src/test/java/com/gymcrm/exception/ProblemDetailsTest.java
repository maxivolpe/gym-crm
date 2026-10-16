package com.gymcrm.exception;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class ProblemDetailsTest {

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    @Test
    void of_sinTransactionIdEnElMdc_noAgregaLaPropiedad() {
        ProblemDetail problem = ProblemDetails.of(HttpStatus.UNAUTHORIZED, "detalle");

        assertEquals(401, problem.getStatus());
        assertEquals("detalle", problem.getDetail());
        assertNull(problem.getProperties());
    }

    @Test
    void of_conTransactionIdEnElMdc_loAgrega() {
        MDC.put("transactionId", "tx-9");

        assertEquals("tx-9", ProblemDetails.of(HttpStatus.FORBIDDEN, "x").getProperties().get("transactionId"));
    }

    @Test
    void withTransactionId_devuelveElMismoObjetoEnriquecido() {
        MDC.put("transactionId", "tx-7");
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.CONFLICT);

        assertSame(problem, ProblemDetails.withTransactionId(problem));
        assertEquals("tx-7", problem.getProperties().get("transactionId"));
    }
}
