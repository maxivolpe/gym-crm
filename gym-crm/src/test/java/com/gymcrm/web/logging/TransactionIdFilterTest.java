package com.gymcrm.web.logging;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class TransactionIdFilterTest {

    private final TransactionIdFilter filter = new TransactionIdFilter();

    @Test
    void doFilterInternal_duranteLaCadenaHayUnTransactionIdEnElMdc_yLoLimpiaAlTerminar() throws Exception {
        HttpServletRequest request = mock(HttpServletRequest.class);
        HttpServletResponse response = mock(HttpServletResponse.class);
        FilterChain chain = mock(FilterChain.class);

        String[] seenDuringChain = new String[1];
        org.mockito.Mockito.doAnswer(invocation -> {
            seenDuringChain[0] = MDC.get(TransactionIdFilter.TRANSACTION_ID_MDC_KEY);
            return null;
        }).when(chain).doFilter(request, response);

        filter.doFilterInternal(request, response, chain);

        assertNotNull(seenDuringChain[0], "el MDC deberia tener un transactionId mientras corre la cadena");
        assertTrue(seenDuringChain[0].length() > 0);
        assertNull(MDC.get(TransactionIdFilter.TRANSACTION_ID_MDC_KEY),
                "el MDC debe quedar limpio despues de que la cadena termina");
        verify(response).setHeader(org.mockito.ArgumentMatchers.eq("X-Transaction-Id"), org.mockito.ArgumentMatchers.anyString());
    }

    @Test
    void doFilterInternal_siLaCadenaLanza_igualLimpiaElMdc() {
        HttpServletRequest request = mock(HttpServletRequest.class);
        HttpServletResponse response = mock(HttpServletResponse.class);
        FilterChain chain = mock(FilterChain.class);

        org.junit.jupiter.api.Assertions.assertThrows(java.io.IOException.class, () -> {
            org.mockito.Mockito.doThrow(new java.io.IOException("boom")).when(chain).doFilter(request, response);
            filter.doFilterInternal(request, response, chain);
        });

        assertNull(MDC.get(TransactionIdFilter.TRANSACTION_ID_MDC_KEY));
    }
}
