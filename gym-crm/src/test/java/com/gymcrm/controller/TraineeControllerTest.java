package com.gymcrm.controller;

import com.gymcrm.domain.Trainee;
import com.gymcrm.domain.Trainer;
import com.gymcrm.domain.TrainingType;
import com.gymcrm.domain.User;
import com.gymcrm.exception.ConflictException;
import com.gymcrm.security.jwt.IssuedToken;
import com.gymcrm.service.AuthenticationService;
import com.gymcrm.service.Registered;
import com.gymcrm.service.TraineeService;
import com.gymcrm.service.TrainerService;
import com.gymcrm.service.TrainingService;
import com.gymcrm.support.WebMvcSliceSecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.hamcrest.Matchers.endsWith;
import static com.gymcrm.support.TestAuth.asUser;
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
@Import(WebMvcSliceSecurityConfig.class)
class TraineeControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private TraineeService traineeService;
    @MockBean
    private TrainerService trainerService;
    @MockBean
    private TrainingService trainingService;
    @MockBean
    private AuthenticationService authenticationService;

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
    void register_datosValidos_devuelve201ConCredencialesYToken() throws Exception {
        when(traineeService.createTraineeProfile("Ana", "Lopez", LocalDate.of(2000, 1, 1), "Calle Falsa 123"))
                .thenReturn(new Registered<>(trainee(1L, "Ana.Lopez", true), "pw-generado-en-claro"));
        when(authenticationService.issueToken("Ana.Lopez")).thenReturn(
                new IssuedToken("jwt-del-alta", Instant.parse("2026-01-15T10:00:00Z"), Instant.parse("2026-01-15T10:30:00Z")));

        mockMvc.perform(post("/api/trainees")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"Ana\",\"lastName\":\"Lopez\",\"dateOfBirth\":\"2000-01-01\",\"address\":\"Calle Falsa 123\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/trainees/Ana.Lopez")))
                .andExpect(jsonPath("$.username").value("Ana.Lopez"))
                .andExpect(jsonPath("$.password").value("pw-generado-en-claro"))
                .andExpect(jsonPath("$.token").value("jwt-del-alta"));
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
        when(traineeService.getTraineeByUsername("Ana.Lopez")).thenReturn(Optional.of(trainee));

        mockMvc.perform(get("/api/trainees/Ana.Lopez").with(asUser("Ana.Lopez")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.firstName").value("Ana"))
                .andExpect(jsonPath("$.trainersList[0].trainerUsername").value("Carlos.Diaz"));
    }

    @Test
    void getProfile_perfilDeOtroTrainee_devuelve403() throws Exception {
        mockMvc.perform(get("/api/trainees/Otro.Trainee").with(asUser("Ana.Lopez")))
                .andExpect(status().isForbidden());
    }

    @Test
    void getProfile_noExiste_devuelve404() throws Exception {
        when(traineeService.getTraineeByUsername("Ana.Lopez")).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/trainees/Ana.Lopez").with(asUser("Ana.Lopez")))
                .andExpect(status().isNotFound());
    }

    @Test
    void updateProfile_datosValidos_devuelve200() throws Exception {
        Trainee existing = trainee(1L, "Ana.Lopez", true);
        when(traineeService.getTraineeByUsername("Ana.Lopez")).thenReturn(Optional.of(existing));
        when(traineeService.updateTraineeProfile(1L, "Ana", "Gomez",
                LocalDate.of(2000, 1, 1), "Calle Nueva 1", false)).thenReturn(existing);

        mockMvc.perform(put("/api/trainees/Ana.Lopez")
                        .with(asUser("Ana.Lopez"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"Ana\",\"lastName\":\"Gomez\",\"dateOfBirth\":\"2000-01-01\",\"address\":\"Calle Nueva 1\",\"isActive\":false}"))
                .andExpect(status().isOk());
    }

    @Test
    void deleteProfile_propioPerfil_devuelve200() throws Exception {
        mockMvc.perform(delete("/api/trainees/Ana.Lopez").with(asUser("Ana.Lopez")))
                .andExpect(status().isOk());
    }

    @Test
    void deleteProfile_perfilDeOtroTrainee_devuelve403YNuncaLlamaAlService() throws Exception {
        mockMvc.perform(delete("/api/trainees/Otro.Trainee").with(asUser("Ana.Lopez")))
                .andExpect(status().isForbidden());

        org.mockito.Mockito.verify(traineeService, org.mockito.Mockito.never())
                .deleteTraineeProfile(org.mockito.ArgumentMatchers.anyString());
    }

    @Test
    void getUnassignedTrainers_devuelve200ConLaLista() throws Exception {
        when(trainerService.getUnassignedTrainers("Ana.Lopez"))
                .thenReturn(List.of(trainer(2L, "Carlos.Diaz")));

        mockMvc.perform(get("/api/trainees/Ana.Lopez/unassigned-trainers").with(asUser("Ana.Lopez")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].trainerUsername").value("Carlos.Diaz"));
    }

    @Test
    void updateTrainerList_trainerReferenciadoNoExiste_devuelve404() throws Exception {
        when(trainerService.getTrainerByUsername("Fantasma")).thenReturn(Optional.empty());

        mockMvc.perform(put("/api/trainees/Ana.Lopez/trainers")
                        .with(asUser("Ana.Lopez"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"trainersList\":[{\"trainerUsername\":\"Fantasma\"}]}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void updateTrainerList_datosValidos_devuelve200() throws Exception {
        when(trainerService.getTrainerByUsername("Carlos.Diaz"))
                .thenReturn(Optional.of(trainer(2L, "Carlos.Diaz")));
        when(traineeService.updateTraineeTrainers(org.mockito.ArgumentMatchers.eq("Ana.Lopez"), anyList()))
                .thenReturn(List.of(trainer(2L, "Carlos.Diaz")));

        mockMvc.perform(put("/api/trainees/Ana.Lopez/trainers")
                        .with(asUser("Ana.Lopez"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"trainersList\":[{\"trainerUsername\":\"Carlos.Diaz\"}]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].trainerUsername").value("Carlos.Diaz"));
    }

    @Test
    void updateTrainerList_listaVacia_esValida_desasignaATodos() throws Exception {
        when(traineeService.updateTraineeTrainers("Ana.Lopez", List.of())).thenReturn(List.of());

        mockMvc.perform(put("/api/trainees/Ana.Lopez/trainers")
                        .with(asUser("Ana.Lopez"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"trainersList\":[]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void updateTrainerList_sinElCampoObligatorio_devuelve400() throws Exception {
        mockMvc.perform(put("/api/trainees/Ana.Lopez/trainers")
                        .with(asUser("Ana.Lopez"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void getTrainings_conFiltrosOpcionales_devuelve200() throws Exception {
        when(trainingService.getTraineeTrainings("Ana.Lopez", LocalDate.of(2026, 1, 1), null, null, null))
                .thenReturn(List.of());

        mockMvc.perform(get("/api/trainees/Ana.Lopez/trainings")
                        .with(asUser("Ana.Lopez"))
                        .param("periodFrom", "2026-01-01"))
                .andExpect(status().isOk());
    }

    @Test
    void setActive_yaEnEseEstado_devuelve409() throws Exception {
        doThrow(new ConflictException("El trainee ya esta activo"))
                .when(traineeService).setTraineeActive("Ana.Lopez", true);

        mockMvc.perform(patch("/api/trainees/Ana.Lopez/status")
                        .with(asUser("Ana.Lopez"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"isActive\":true}"))
                .andExpect(status().isConflict());
    }

    @Test
    void setActive_perfilDeOtroTrainee_devuelve403() throws Exception {
        mockMvc.perform(patch("/api/trainees/Otro.Trainee/status")
                        .with(asUser("Ana.Lopez"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"isActive\":true}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void updateProfile_traineeInexistente_devuelve404() throws Exception {
        when(traineeService.getTraineeByUsername("Ana.Lopez")).thenReturn(Optional.empty());

        mockMvc.perform(put("/api/trainees/Ana.Lopez")
                        .with(asUser("Ana.Lopez"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"Ana\",\"lastName\":\"Gomez\",\"isActive\":true}"))
                .andExpect(status().isNotFound());
    }
}
