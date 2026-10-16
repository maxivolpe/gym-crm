package com.gymcrm.facade;

import com.gymcrm.domain.Trainee;
import com.gymcrm.domain.Trainer;
import com.gymcrm.security.jwt.IssuedToken;
import com.gymcrm.service.AuthenticationService;
import com.gymcrm.service.Registered;
import com.gymcrm.service.TraineeService;
import com.gymcrm.service.TrainerService;
import com.gymcrm.service.TrainingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * El Facade no tiene logica propia, solo delega: estos tests verifican exactamente eso, que cada
 * metodo publico llama al metodo correcto del Service correcto con los argumentos correctos.
 */
@ExtendWith(MockitoExtension.class)
class GymFacadeTest {

    @Mock
    private TraineeService traineeService;
    @Mock
    private TrainerService trainerService;
    @Mock
    private TrainingService trainingService;
    @Mock
    private AuthenticationService authenticationService;

    private GymFacade facade;

    @BeforeEach
    void setUp() {
        facade = new GymFacade(traineeService, trainerService, trainingService, authenticationService);
    }

    @Test
    void login_delegaEnAuthenticationServiceYDevuelveElToken() {
        IssuedToken token = new IssuedToken("jwt", Instant.parse("2026-01-15T10:00:00Z"),
                Instant.parse("2026-01-15T10:30:00Z"));
        when(authenticationService.login("John.Doe", "pw")).thenReturn(token);

        assertEquals(token, facade.login("John.Doe", "pw"));
    }

    @Test
    void changePassword_delegaEnAuthenticationService() {
        facade.changePassword("John.Doe", "old", "new");

        verify(authenticationService).changePassword("John.Doe", "old", "new");
    }

    @Test
    void createTrainee_delegaEnTraineeService() {
        Registered<Trainee> expected = new Registered<>(new Trainee(), "pw");
        when(traineeService.createTraineeProfile("Ana", "Lopez", LocalDate.of(2000, 1, 1), "Dir"))
                .thenReturn(expected);

        Registered<Trainee> result = facade.createTrainee("Ana", "Lopez", LocalDate.of(2000, 1, 1), "Dir");

        assertEquals(expected, result);
    }

    @Test
    void setTraineeActive_delegaEnTraineeService() {
        facade.setTraineeActive("u", false);

        verify(traineeService).setTraineeActive("u", false);
    }

    @Test
    void deleteTrainee_delegaEnTraineeService() {
        facade.deleteTrainee("u");

        verify(traineeService).deleteTraineeProfile("u");
    }

    @Test
    void listTrainees_delegaEnTraineeService() {
        facade.listTrainees();

        verify(traineeService).getAllTrainees();
    }

    @Test
    void updateTraineeTrainers_delegaEnTraineeService() {
        facade.updateTraineeTrainers("u", List.of(1L, 2L));

        verify(traineeService).updateTraineeTrainers("u", List.of(1L, 2L));
    }

    @Test
    void createTrainer_delegaEnTrainerService() {
        Registered<Trainer> expected = new Registered<>(new Trainer(), "pw");
        when(trainerService.createTrainerProfile("Carlos", "Diaz", "FITNESS")).thenReturn(expected);

        assertEquals(expected, facade.createTrainer("Carlos", "Diaz", "FITNESS"));
    }

    @Test
    void listUnassignedTrainers_delegaEnTrainerService() {
        facade.listUnassignedTrainers("Ana.Lopez");

        verify(trainerService).getUnassignedTrainers("Ana.Lopez");
    }

    @Test
    void scheduleTraining_delegaEnTrainingService() {
        LocalDate date = LocalDate.of(2026, 9, 1);

        facade.scheduleTraining("u", 1L, 2L, "Sesion", "CARDIO", date, 45);

        verify(trainingService).createTraining("u", 1L, 2L, "Sesion", "CARDIO", date, 45);
    }

    @Test
    void listTraineeTrainings_delegaEnTrainingService() {
        LocalDate from = LocalDate.of(2026, 1, 1);

        facade.listTraineeTrainings("u", from, null, "Carlos", "CARDIO");

        verify(trainingService).getTraineeTrainings("u", from, null, "Carlos", "CARDIO");
    }

    @Test
    void listTrainings_delegaEnTrainingService() {
        facade.listTrainings();

        verify(trainingService).getAllTrainings();
    }

    @Test
    void updateTrainee_delegaEnTraineeService() {
        LocalDate dob = LocalDate.of(2000, 1, 1);

        facade.updateTrainee(1L, "Ana", "Lopez", dob, "Dir", true);

        verify(traineeService).updateTraineeProfile(1L, "Ana", "Lopez", dob, "Dir", true);
    }

    @Test
    void updateTrainer_delegaEnTrainerService() {
        facade.updateTrainer(1L, "Carlos", "Diaz", "YOGA", true);

        verify(trainerService).updateTrainerProfile(1L, "Carlos", "Diaz", "YOGA", true);
    }

    @Test
    void setTrainerActive_delegaEnTrainerService() {
        facade.setTrainerActive("u", true);

        verify(trainerService).setTrainerActive("u", true);
    }

    @Test
    void listTrainers_delegaEnTrainerService() {
        facade.listTrainers();

        verify(trainerService).getAllTrainers();
    }

    @Test
    void listTrainerTrainings_delegaEnTrainingService() {
        facade.listTrainerTrainings("u", null, null, "Ana");

        verify(trainingService).getTrainerTrainings("u", null, null, "Ana");
    }
}
