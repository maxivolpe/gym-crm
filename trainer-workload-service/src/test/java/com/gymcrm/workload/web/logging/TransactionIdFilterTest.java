package com.gymcrm.workload.web.logging;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class TransactionIdFilterTest {

    private static final String UUID_FORMAT = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

    private final TransactionIdFilter filter = new TransactionIdFilter();

    /** Corre el filtro y devuelve el id que vio la cadena (lo que habria en el MDC mientras se atiende el request). */
    private String idSeenByTheChain(MockHttpServletRequest request, MockHttpServletResponse response) throws Exception {
        AtomicReference<String> seen = new AtomicReference<>();
        filter.doFilter(request, response, (req, res) -> seen.set(MDC.get(TransactionIdFilter.TRANSACTION_ID_MDC_KEY)));
        return seen.get();
    }

    @Test
    @DisplayName("adopta el X-Transaction-Id que manda gym-crm: el mismo id queda en los logs de los dos servicios")
    void adoptaElIdEntrante() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Transaction-Id", "9fbe95b4-ca1d-4a25-9241-5775cfa5fc44");
        MockHttpServletResponse response = new MockHttpServletResponse();

        String seen = idSeenByTheChain(request, response);

        assertThat(seen).isEqualTo("9fbe95b4-ca1d-4a25-9241-5775cfa5fc44");
        assertThat(response.getHeader("X-Transaction-Id")).isEqualTo("9fbe95b4-ca1d-4a25-9241-5775cfa5fc44");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @DisplayName("sin id entrante genera uno propio (alguien llama directo al microservicio)")
    void sinIdEntrante_generaUno(String missing) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        if (missing != null) {
            request.addHeader("X-Transaction-Id", missing);
        }
        MockHttpServletResponse response = new MockHttpServletResponse();

        String seen = idSeenByTheChain(request, response);

        assertThat(seen).matches(UUID_FORMAT);
        assertThat(response.getHeader("X-Transaction-Id")).isEqualTo(seen);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "corto",                                          // menos de 8 caracteres
            "falso\nHTTP 200 admin logueado",                 // salto de linea: intento de falsificar una linea de log
            "id con espacios y mas",                          // espacios
            "<script>alert(1)</script>",                      // HTML
            "abcdefgh'; DROP TABLE trainer_workloads;--",     // SQL
            "id-valido-pero-con-acentos-áéíóú-0123456789",    // fuera del alfabeto permitido
            "0123456789012345678901234567890123456789012345678901234567890123456789"   // mas de 64
    })
    @DisplayName("un id entrante con forma de ataque se DESCARTA y se genera uno propio")
    void idInvalido_seReemplaza(String hostile) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Transaction-Id", hostile);
        MockHttpServletResponse response = new MockHttpServletResponse();

        String seen = idSeenByTheChain(request, response);

        assertThat(seen).isNotEqualTo(hostile).matches(UUID_FORMAT);
        assertThat(response.getHeader("X-Transaction-Id")).doesNotContain("\n");
    }

    @Test
    @DisplayName("el MDC se limpia al terminar el request (el hilo se reutiliza)")
    void limpiaElMdcAlTerminar() throws Exception {
        idSeenByTheChain(new MockHttpServletRequest(), new MockHttpServletResponse());

        assertThat(MDC.get(TransactionIdFilter.TRANSACTION_ID_MDC_KEY)).isNull();
    }

    @Test
    @DisplayName("el MDC se limpia tambien si la cadena falla")
    void limpiaElMdcSiLaCadenaFalla() {
        try {
            filter.doFilter(new MockHttpServletRequest(), new MockHttpServletResponse(), (req, res) -> {
                throw new IllegalStateException("fallo");
            });
        } catch (Exception expected) {
            // lo que importa es el estado del MDC
        }

        assertThat(MDC.get(TransactionIdFilter.TRANSACTION_ID_MDC_KEY)).isNull();
    }
}
