package com.gymcrm.exception;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Los errores que genera Spring MVC por su cuenta (metodo no soportado, tipo de contenido no soportado, cuerpo ilegible)
 * tambien tienen que llevar el transactionId en el cuerpo: la clase base del handler los arma con el cuerpo en null y
 * lo crea recien en su implementacion, y antes de este test esas respuestas salian sin id (solo lo llevaban las que
 * armaba GlobalExceptionHandler).
 */
class SpringMvcErrorsTransactionIdTest {

    @RestController
    static class Dummy {
        @GetMapping("/solo-get")
        String soloGet() {
            return "ok";
        }

        @PostMapping(value = "/json", consumes = MediaType.APPLICATION_JSON_VALUE)
        String json(@RequestBody java.util.Map<String, Object> body) {
            return "ok";
        }
    }

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new Dummy()).setControllerAdvice(new GlobalExceptionHandler()).build();
        MDC.put("transactionId", "tx-mvc-12345678");
    }

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    @Test
    @DisplayName("405 (metodo no soportado) lleva el transactionId en el cuerpo")
    void metodoNoSoportado_llevaElId() throws Exception {
        mockMvc.perform(delete("/solo-get"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.transactionId").value("tx-mvc-12345678"));
    }

    @Test
    @DisplayName("415 (tipo de contenido no soportado) lleva el transactionId en el cuerpo")
    void tipoDeContenidoNoSoportado_llevaElId() throws Exception {
        mockMvc.perform(post("/json").contentType(MediaType.TEXT_PLAIN).content("x"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.transactionId").value("tx-mvc-12345678"));
    }

    @Test
    @DisplayName("400 (JSON ilegible) lleva el transactionId en el cuerpo")
    void jsonIlegible_llevaElId() throws Exception {
        mockMvc.perform(post("/json").contentType(MediaType.APPLICATION_JSON).content("{roto"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.transactionId").value("tx-mvc-12345678"));
    }

    @Test
    @DisplayName("404 de una ruta que no existe lleva el transactionId en el cuerpo")
    void rutaInexistente_llevaElId() throws Exception {
        mockMvc.perform(get("/no-existe"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.transactionId").value("tx-mvc-12345678"));
    }

    @Test
    @DisplayName("sin transactionId en el contexto no inventa uno ni falla")
    void sinId_noAgregaLaPropiedad() throws Exception {
        MDC.clear();

        mockMvc.perform(delete("/solo-get"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.transactionId").doesNotExist());
    }
}
