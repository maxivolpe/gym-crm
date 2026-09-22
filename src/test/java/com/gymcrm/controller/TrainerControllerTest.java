package com.gymcrm.controller;

import com.gymcrm.domain.Trainer;
import com.gymcrm.domain.TrainingType;
import com.gymcrm.domain.User;
import com.gymcrm.exception.ConflictException;
import com.gymcrm.service.TrainerService;
import com.gymcrm.service.TrainingService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Optional;

import static org.hamcrest.Matchers.endsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(TrainerController.class)
class TrainerControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private TrainerService trainerService;
    @MockBean
    private TrainingService trainingService;

    private String basic(String username, String password) {
        String raw = username + ":" + password;
        return "Basic " + Base64.getEncoder().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    private Trainer trainer(Long id, String username, boolean active) {
        Trainer t = new Trainer(new User("Carlos", "Diaz", username, "pw", active), new TrainingType("FITNESS"));
        t.setId(id);
        return t;
    }

    @Test
    void register_datosValidos_devuelve201ConCredenciales() throws Exception {
        when(trainerService.createTrainerProfile("Carlos", "Diaz", "FITNESS"))
                .thenReturn(trainer(1L, "Carlos.Diaz", true));

        mockMvc.perform(post("/api/trainers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"Carlos\",\"lastName\":\"Diaz\",\"specialization\":\"FITNESS\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/trainers/Carlos.Diaz")))
                .andExpect(jsonPath("$.username").value("Carlos.Diaz"));
    }

    @Test
    void register_sinEspecialidad_devuelve400() throws Exception {
        mockMvc.perform(post("/api/trainers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"Carlos\",\"lastName\":\"Diaz\",\"specialization\":\"\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void getProfile_propioPerfil_devuelve200() throws Exception {
        when(trainerService.getTrainerByUsername("Carlos.Diaz", "pw"))
                .thenReturn(Optional.of(trainer(1L, "Carlos.Diaz", true)));

        mockMvc.perform(get("/api/trainers/Carlos.Diaz").header("Authorization", basic("Carlos.Diaz", "pw")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.specialization").value("FITNESS"));
    }

    @Test
    void getProfile_perfilDeOtroUsuario_devuelve403() throws Exception {
        mockMvc.perform(get("/api/trainers/Otro.Trainer").header("Authorization", basic("Carlos.Diaz", "pw")))
                .andExpect(status().isForbidden());
    }

    @Test
    void getProfile_noExiste_devuelve404() throws Exception {
        when(trainerService.getTrainerByUsername("Carlos.Diaz", "pw")).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/trainers/Carlos.Diaz").header("Authorization", basic("Carlos.Diaz", "pw")))
                .andExpect(status().isNotFound());
    }

    @Test
    void updateProfile_ignoraLaEspecialidadEnviadaYReenviaLaActual() throws Exception {
        Trainer existing = trainer(1L, "Carlos.Diaz", true);
        when(trainerService.getTrainerByUsername("Carlos.Diaz", "pw")).thenReturn(Optional.of(existing));
        when(trainerService.updateTrainerProfile(eq("Carlos.Diaz"), eq("pw"), eq(1L), any(), any(), eq("FITNESS"), anyBoolean()))
                .thenReturn(existing);

        mockMvc.perform(put("/api/trainers/Carlos.Diaz")
                        .header("Authorization", basic("Carlos.Diaz", "pw"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"Carlos\",\"lastName\":\"Diaz\",\"specialization\":\"YOGA\",\"isActive\":true}"))
                .andExpect(status().isOk());
    }

    @Test
    void getTrainings_propioUsername_devuelve200() throws Exception {
        when(trainingService.getTrainerTrainings("Carlos.Diaz", "pw", null, null, null))
                .thenReturn(java.util.List.of());

        mockMvc.perform(get("/api/trainers/Carlos.Diaz/trainings").header("Authorization", basic("Carlos.Diaz", "pw")))
                .andExpect(status().isOk());
    }

    @Test
    void setActive_yaEnEseEstado_devuelve409() throws Exception {
        doThrow(new ConflictException("El trainer ya esta activo"))
                .when(trainerService).setTrainerActive("Carlos.Diaz", "pw", true);

        mockMvc.perform(patch("/api/trainers/Carlos.Diaz/status")
                        .header("Authorization", basic("Carlos.Diaz", "pw"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"isActive\":true}"))
                .andExpect(status().isConflict());
    }

    @Test
    void setActive_faltaElCampoIsActive_devuelve400() throws Exception {
        mockMvc.perform(patch("/api/trainers/Carlos.Diaz/status")
                        .header("Authorization", basic("Carlos.Diaz", "pw"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void updateProfile_trainerInexistente_devuelve404() throws Exception {
        when(trainerService.getTrainerByUsername("Carlos.Diaz", "pw")).thenReturn(Optional.empty());

        mockMvc.perform(put("/api/trainers/Carlos.Diaz")
                        .header("Authorization", basic("Carlos.Diaz", "pw"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"Carlos\",\"lastName\":\"Diaz\",\"isActive\":true}"))
                .andExpect(status().isNotFound());
    }
}
