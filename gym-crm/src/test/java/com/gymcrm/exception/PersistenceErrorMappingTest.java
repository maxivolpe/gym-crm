package com.gymcrm.exception;

import com.gymcrm.domain.Trainee;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.dao.TransientDataAccessResourceException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Las fallas de PERSISTENCIA que son previsibles no pueden salir como 500: perder una carrera contra otra
 * operacion es un 409 (el cliente reintenta) y una base que no responde es un 503. Un controller de mentira
 * lanza cada excepcion y se mira lo que contesta el GlobalExceptionHandler real. Nacio de un hallazgo real: dos
 * DELETE simultaneos del mismo trainee daban 500 para el que perdia la carrera.
 */
class PersistenceErrorMappingTest {

    private static final String SECRET_DETAIL = "Unique index PUBLIC.USERS(USERNAME) VALUES ('secreto')";

    @RestController
    static class Thrower {
        @GetMapping("/optimistic")
        void optimistic() {
            throw new ObjectOptimisticLockingFailureException(Trainee.class, 117L);
        }

        @GetMapping("/lock")
        void lock() {
            throw new CannotAcquireLockException(SECRET_DETAIL);
        }

        @GetMapping("/integrity")
        void integrity() {
            throw new DataIntegrityViolationException(SECRET_DETAIL);
        }

        @GetMapping("/db-down")
        void dbDown() {
            throw new DataAccessResourceFailureException(SECRET_DETAIL);
        }

        @GetMapping("/no-connection")
        void noConnection() {
            throw new CannotCreateTransactionException(SECRET_DETAIL);
        }

        @GetMapping("/query-timeout")
        void queryTimeout() {
            throw new QueryTimeoutException(SECRET_DETAIL);
        }

        @GetMapping("/transient")
        void transientFailure() {
            throw new TransientDataAccessResourceException(SECRET_DETAIL);
        }

        @GetMapping("/unexpected")
        void unexpected() {
            throw new IllegalStateException(SECRET_DETAIL);
        }
    }

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new Thrower()).setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @Test
    @DisplayName("perder una carrera contra otra operacion (bloqueo optimista, bloqueo no obtenido) -> 409")
    void concurrencia_409() throws Exception {
        for (String path : new String[]{"/optimistic", "/lock"}) {
            mockMvc.perform(get(path))
                    .andExpect(status().isConflict())
                    .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                    .andExpect(jsonPath("$.detail").value(containsString("se puede reintentar")));
        }
    }

    @Test
    @DisplayName("una restriccion de la base violada -> 409, sin devolver el mensaje de la base")
    void integridad_409SinFiltrar() throws Exception {
        mockMvc.perform(get("/integrity"))
                .andExpect(status().isConflict())
                .andExpect(content().string(not(containsString("secreto"))))
                .andExpect(content().string(not(containsString("PUBLIC.USERS"))));
    }

    @Test
    @DisplayName("la base de datos no responde -> 503, sin devolver el mensaje de la base")
    void baseNoDisponible_503() throws Exception {
        for (String path : new String[]{"/db-down", "/no-connection", "/query-timeout", "/transient"}) {
            mockMvc.perform(get(path))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                    .andExpect(jsonPath("$.detail").value(containsString("reintente mas tarde")))
                    .andExpect(content().string(not(containsString("secreto"))));
        }
    }

    @Test
    @DisplayName("lo verdaderamente imprevisto sigue siendo 500, pero generico: sin detalles internos")
    void imprevisto_500Generico() throws Exception {
        mockMvc.perform(get("/unexpected"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(not(containsString("secreto"))));
    }
}
