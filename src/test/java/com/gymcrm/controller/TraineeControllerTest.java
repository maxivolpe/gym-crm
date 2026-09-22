package com.gymcrm.controller;

import com.gymcrm.domain.Trainee;
import com.gymcrm.domain.Trainer;
import com.gymcrm.domain.TrainingType;
import com.gymcrm.domain.User;
import com.gymcrm.exception.ConflictException;
import com.gymcrm.service.TraineeService;
import com.gymcrm.service.TrainerService;
import com.gymcrm.service.TrainingService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

import static org.hamcrest.Matchers.endsWith;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(TraineeController.class)
class TraineeControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private TraineeService traineeService;
    @MockBean
    private TrainerService trainerService;
    @MockBean
    private TrainingService trainingService;

    private String basic(String username, String password) {
        String raw = username + ":" + password;
        return "Basic " + Base64.getEncoder().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    private Trainee trainee(Long id, String username, boolean active) {
        Trainee t = new Trainee(new User("Ana", "Lopez", username, "pw", active),
                LocalDate.of(2000, 1, 1), "Calle Falsa 123");
        t.setId(id);
        return t;
    }

    private Trainer trainer(Long id, String username) {
        Trainer t = new Trainer(new User("Carlos", "Diaz", username, "pw", true), new TrainingType("FITNESS"));
        t.setId(id);
        return t;
    }

    @Test
    void register_datosValidos_devuelve201ConCredenciales() throws Exception {
        when(traineeService.createTraineeProfile("Ana", "Lopez", LocalDate.of(2000, 1, 1), "Calle Falsa 123"))
                .thenReturn(trainee(1L, "Ana.Lopez", true));

        mockMvc.perform(post("/api/trainees")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"Ana\",\"lastName\":\"Lopez\",\"dateOfBirth\":\"2000-01-01\",\"address\":\"Calle Falsa 123\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/trainees/Ana.Lopez")))
                .andExpect(jsonPath("$.username").value("Ana.Lopez"))
                .andExpect(jsonPath("$.password").value("pw"));
    }

    @Test
    void register_sinApellido_devuelve400() throws Exception {
        mockMvc.perform(post("/api/trainees")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"Ana\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void getProfile_propioPerfil_devuelve200ConTrainersAnidados() throws Exception {
        Trainee trainee = trainee(1L, "Ana.Lopez", true);
        trainee.getTrainers().add(trainer(2L, "Carlos.Diaz"));
        when(traineeService.getTraineeByUsername("Ana.Lopez", "pw")).thenReturn(Optional.of(trainee));

        mockMvc.perform(get("/api/trainees/Ana.Lopez").header("Authorization", basic("Ana.Lopez", "pw")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.firstName").value("Ana"))
                .andExpect(jsonPath("$.trainersList[0].trainerUsername").value("Carlos.Diaz"));
    }

    @Test
    void getProfile_perfilDeOtroTrainee_devuelve403() throws Exception {
        mockMvc.perform(get("/api/trainees/Otro.Trainee").header("Authorization", basic("Ana.Lopez", "pw")))
                .andExpect(status().isForbidden());
    }

    @Test
    void getProfile_noExiste_devuelve404() throws Exception {
        when(traineeService.getTraineeByUsername("Ana.Lopez", "pw")).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/trainees/Ana.Lopez").header("Authorization", basic("Ana.Lopez", "pw")))
                .andExpect(status().isNotFound());
    }

    @Test
    void updateProfile_datosValidos_devuelve200() throws Exception {
        Trainee existing = trainee(1L, "Ana.Lopez", true);
        when(traineeService.getTraineeByUsername("Ana.Lopez", "pw")).thenReturn(Optional.of(existing));
        when(traineeService.updateTraineeProfile("Ana.Lopez", "pw", 1L, "Ana", "Gomez",
                LocalDate.of(2000, 1, 1), "Calle Nueva 1", false)).thenReturn(existing);

        mockMvc.perform(put("/api/trainees/Ana.Lopez")
                        .header("Authorization", basic("Ana.Lopez", "pw"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"Ana\",\"lastName\":\"Gomez\",\"dateOfBirth\":\"2000-01-01\",\"address\":\"Calle Nueva 1\",\"isActive\":false}"))
                .andExpect(status().isOk());
    }

    @Test
    void deleteProfile_propioPerfil_devuelve200() throws Exception {
        mockMvc.perform(delete("/api/trainees/Ana.Lopez").header("Authorization", basic("Ana.Lopez", "pw")))
                .andExpect(status().isOk());
    }

    @Test
    void deleteProfile_perfilDeOtroTrainee_devuelve403YNuncaLlamaAlService() throws Exception {
        mockMvc.perform(delete("/api/trainees/Otro.Trainee").header("Authorization", basic("Ana.Lopez", "pw")))
                .andExpect(status().isForbidden());

        org.mockito.Mockito.verify(traineeService, org.mockito.Mockito.never())
                .deleteTraineeProfile(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString());
    }

    @Test
    void getUnassignedTrainers_devuelve200ConLaLista() throws Exception {
        when(trainerService.getUnassignedTrainers("Ana.Lopez", "pw"))
                .thenReturn(List.of(trainer(2L, "Carlos.Diaz")));

        mockMvc.perform(get("/api/trainees/Ana.Lopez/unassigned-trainers").header("Authorization", basic("Ana.Lopez", "pw")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].trainerUsername").value("Carlos.Diaz"));
    }

    @Test
    void updateTrainerList_trainerReferenciadoNoExiste_devuelve404() throws Exception {
        when(trainerService.findByUsername("Ana.Lopez", "pw", "Fantasma")).thenReturn(Optional.empty());

        mockMvc.perform(put("/api/trainees/Ana.Lopez/trainers")
                        .header("Authorization", basic("Ana.Lopez", "pw"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"trainersList\":[{\"trainerUsername\":\"Fantasma\"}]}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void updateTrainerList_datosValidos_devuelve200() throws Exception {
        when(trainerService.findByUsername("Ana.Lopez", "pw", "Carlos.Diaz"))
                .thenReturn(Optional.of(trainer(2L, "Carlos.Diaz")));
        when(traineeService.updateTraineeTrainers(org.mockito.ArgumentMatchers.eq("Ana.Lopez"),
                org.mockito.ArgumentMatchers.eq("pw"), anyList()))
                .thenReturn(List.of(trainer(2L, "Carlos.Diaz")));

        mockMvc.perform(put("/api/trainees/Ana.Lopez/trainers")
                        .header("Authorization", basic("Ana.Lopez", "pw"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"trainersList\":[{\"trainerUsername\":\"Carlos.Diaz\"}]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].trainerUsername").value("Carlos.Diaz"));
    }

    @Test
    void updateTrainerList_listaVacia_esValida_desasignaATodos() throws Exception {
        when(traineeService.updateTraineeTrainers("Ana.Lopez", "pw", List.of())).thenReturn(List.of());

        mockMvc.perform(put("/api/trainees/Ana.Lopez/trainers")
                        .header("Authorization", basic("Ana.Lopez", "pw"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"trainersList\":[]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void updateTrainerList_sinElCampoObligatorio_devuelve400() throws Exception {
        mockMvc.perform(put("/api/trainees/Ana.Lopez/trainers")
                        .header("Authorization", basic("Ana.Lopez", "pw"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void getTrainings_conFiltrosOpcionales_devuelve200() throws Exception {
        when(trainingService.getTraineeTrainings("Ana.Lopez", "pw", LocalDate.of(2026, 1, 1), null, null, null))
                .thenReturn(List.of());

        mockMvc.perform(get("/api/trainees/Ana.Lopez/trainings")
                        .header("Authorization", basic("Ana.Lopez", "pw"))
                        .param("periodFrom", "2026-01-01"))
                .andExpect(status().isOk());
    }

    @Test
    void setActive_yaEnEseEstado_devuelve409() throws Exception {
        doThrow(new ConflictException("El trainee ya esta activo"))
                .when(traineeService).setTraineeActive("Ana.Lopez", "pw", true);

        mockMvc.perform(patch("/api/trainees/Ana.Lopez/status")
                        .header("Authorization", basic("Ana.Lopez", "pw"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"isActive\":true}"))
                .andExpect(status().isConflict());
    }

    @Test
    void setActive_perfilDeOtroTrainee_devuelve403() throws Exception {
        mockMvc.perform(patch("/api/trainees/Otro.Trainee/status")
                        .header("Authorization", basic("Ana.Lopez", "pw"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"isActive\":true}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void updateProfile_traineeInexistente_devuelve404() throws Exception {
        when(traineeService.getTraineeByUsername("Ana.Lopez", "pw")).thenReturn(Optional.empty());

        mockMvc.perform(put("/api/trainees/Ana.Lopez")
                        .header("Authorization", basic("Ana.Lopez", "pw"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"Ana\",\"lastName\":\"Gomez\",\"isActive\":true}"))
                .andExpect(status().isNotFound());
    }
}
