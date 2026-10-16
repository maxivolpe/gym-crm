package com.gymcrm;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** El contrato Swagger documenta el X-Transaction-Id en las respuestas y los codigos de la integracion. */
@SpringBootTest
@AutoConfigureMockMvc
class TransactionIdOpenApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void lasRespuestasDocumentanLaCabeceraXTransactionId_tambienLasDelLogoutAgregadoAMano() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/trainings'].post.responses['200'].headers['X-Transaction-Id']").exists())
                .andExpect(jsonPath("$.paths['/api/trainings'].post.responses['400'].headers['X-Transaction-Id']").exists())
                .andExpect(jsonPath("$.paths['/api/trainees/{username}'].get.responses['404'].headers['X-Transaction-Id']")
                        .exists())
                .andExpect(jsonPath("$.paths['/api/auth/logout'].post.responses['204'].headers['X-Transaction-Id']").exists());
    }

    @Test
    void lasOperacionesQueAvisanAlMicroserviciodocumentan502_503_504() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(jsonPath("$.paths['/api/trainings'].post.responses['502']").exists())
                .andExpect(jsonPath("$.paths['/api/trainings'].post.responses['503']").exists())
                .andExpect(jsonPath("$.paths['/api/trainings'].post.responses['504']").exists())
                .andExpect(jsonPath("$.paths['/api/trainees/{username}'].delete.responses['503']").exists())
                .andExpect(jsonPath("$.paths['/api/trainees/{username}'].delete.responses['504']").exists());
    }
}
