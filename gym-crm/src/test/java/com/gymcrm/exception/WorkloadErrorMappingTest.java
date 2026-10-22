package com.gymcrm.exception;

import com.gymcrm.integration.workload.WorkloadRejectedException;
import com.gymcrm.integration.workload.WorkloadTimeoutException;
import com.gymcrm.integration.workload.WorkloadUnavailableException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Que codigo HTTP recibe el cliente por cada falla de la integracion. Un controller de mentira lanza cada
 * excepcion y se mira lo que contesta el GlobalExceptionHandler real.
 */
class WorkloadErrorMappingTest {

    @RestController
    static class Thrower {
        @GetMapping("/unavailable")
        void unavailable() {
            throw new WorkloadUnavailableException("circuito abierto", null);
        }

        @GetMapping("/timeout")
        void timeout() {
            throw new WorkloadTimeoutException("sin respuesta", null);
        }

        @GetMapping("/rejected")
        void rejected() {
            throw new WorkloadRejectedException("credenciales rechazadas", null);
        }
    }

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new Thrower()).setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("no disponible -> 503, y avisa que la operacion no se realizo")
    void unavailable_503() throws Exception {
        mockMvc.perform(get("/unavailable"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.detail").value(containsString("broker de mensajeria")))
                .andExpect(jsonPath("$.detail").value(containsString("La operacion no se realizo")));
    }

    @Test
    @DisplayName("timeout -> 504, y avisa que la operacion no se realizo")
    void timeout_504() throws Exception {
        mockMvc.perform(get("/timeout"))
                .andExpect(status().isGatewayTimeout())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.detail").value(containsString("no confirmo a tiempo")))
                .andExpect(jsonPath("$.detail").value(containsString("La operacion no se realizo")));
    }

    @Test
    @DisplayName("rechazo del broker -> 502, y avisa que la operacion no se realizo")
    void rejected_502() throws Exception {
        mockMvc.perform(get("/rejected"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.detail").value(containsString("rechazo el aviso")))
                .andExpect(jsonPath("$.detail").value(containsString("La operacion no se realizo")));
    }
}
