package com.gymcrm.controller;

import com.gymcrm.domain.Trainee;
import com.gymcrm.domain.Trainer;
import com.gymcrm.domain.TrainingType;
import com.gymcrm.domain.User;
import com.gymcrm.exception.AccessDeniedException;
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

import java.time.LocalDate;
import java.util.Optional;

import static com.gymcrm.support.TestAuth.asUser;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(TrainingController.class)
@Import(WebMvcSliceSecurityConfig.class)
class TrainingControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private TrainingService trainingService;
    @MockBean
    private TraineeService traineeService;
    @MockBean
    private TrainerService trainerService;

    private Trainee trainee(Long id, String username) {
        Trainee t = new Trainee(new User("Ana", "Lopez", username, "pw", true), LocalDate.of(2000, 1, 1), "x");
        t.setId(id);
        return t;
    }

    private Trainer trainer(Long id, String username) {
        Trainer t = new Trainer(new User("Carlos", "Diaz", username, "pw", true), new TrainingType("FITNESS"));
        t.setId(id);
        return t;
    }

    @Test
    void addTraining_referenciasValidas_devuelve200YDerivaElTipoDeLaEspecialidadDelTrainer() throws Exception {
        when(traineeService.getTraineeByUsername("Ana.Lopez"))
                .thenReturn(Optional.of(trainee(1L, "Ana.Lopez")));
        when(trainerService.getTrainerByUsername("Carlos.Diaz"))
                .thenReturn(Optional.of(trainer(2L, "Carlos.Diaz")));

        mockMvc.perform(post("/api/trainings")
                        .with(asUser("Ana.Lopez"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"traineeUsername\":\"Ana.Lopez\",\"trainerUsername\":\"Carlos.Diaz\"," +
                                "\"trainingName\":\"Sesion\",\"trainingDate\":\"2026-02-01\",\"trainingDuration\":60}"))
                .andExpect(status().isOk());

        verify(trainingService).createTraining("Ana.Lopez", 1L, 2L, "Sesion", "FITNESS",
                LocalDate.of(2026, 2, 1), 60);
    }

    @Test
    void addTraining_elQueAgendaNoEsNiElTraineeNiElTrainer_devuelve403() throws Exception {
        when(traineeService.getTraineeByUsername("Ana.Lopez"))
                .thenReturn(Optional.of(trainee(1L, "Ana.Lopez")));
        when(trainerService.getTrainerByUsername("Carlos.Diaz"))
                .thenReturn(Optional.of(trainer(2L, "Carlos.Diaz")));
        when(trainingService.createTraining("Intruso", 1L, 2L, "Sesion", "FITNESS",
                LocalDate.of(2026, 2, 1), 60))
                .thenThrow(new AccessDeniedException("no es parte del training"));

        mockMvc.perform(post("/api/trainings")
                        .with(asUser("Intruso"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"traineeUsername\":\"Ana.Lopez\",\"trainerUsername\":\"Carlos.Diaz\"," +
                                "\"trainingName\":\"Sesion\",\"trainingDate\":\"2026-02-01\",\"trainingDuration\":60}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void addTraining_traineeInexistente_devuelve404() throws Exception {
        when(traineeService.getTraineeByUsername("Fantasma")).thenReturn(Optional.empty());

        mockMvc.perform(post("/api/trainings")
                        .with(asUser("Ana.Lopez"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"traineeUsername\":\"Fantasma\",\"trainerUsername\":\"Carlos.Diaz\"," +
                                "\"trainingName\":\"Sesion\",\"trainingDate\":\"2026-02-01\",\"trainingDuration\":60}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void addTraining_duracionNegativa_devuelve400() throws Exception {
        mockMvc.perform(post("/api/trainings")
                        .with(asUser("Ana.Lopez"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"traineeUsername\":\"Ana.Lopez\",\"trainerUsername\":\"Carlos.Diaz\"," +
                                "\"trainingName\":\"Sesion\",\"trainingDate\":\"2026-02-01\",\"trainingDuration\":-1}"))
                .andExpect(status().isBadRequest());
    }
}
