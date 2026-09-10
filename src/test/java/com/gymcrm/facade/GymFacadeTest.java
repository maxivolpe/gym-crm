package com.gymcrm.facade;

import com.gymcrm.domain.Trainee;
import com.gymcrm.service.AuthenticationService;
import com.gymcrm.service.TraineeService;
import com.gymcrm.service.TrainerService;
import com.gymcrm.service.TrainingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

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
    void authenticate_delegaEnAuthenticationService() {
        facade.authenticate("John.Doe", "pw");

        verify(authenticationService).authenticate("John.Doe", "pw");
    }

    @Test
    void changePassword_delegaEnAuthenticationService() {
        facade.changePassword("John.Doe", "old", "new");

        verify(authenticationService).changePassword("John.Doe", "old", "new");
    }

    @Test
    void createTrainee_delegaEnTraineeService() {
        Trainee expected = new Trainee();
        when(traineeService.createTraineeProfile("Ana", "Lopez", LocalDate.of(2000, 1, 1), "Dir"))
                .thenReturn(expected);

        Trainee result = facade.createTrainee("Ana", "Lopez", LocalDate.of(2000, 1, 1), "Dir");

        assertEquals(expected, result);
    }

    @Test
    void setTraineeActive_delegaEnTraineeService() {
        facade.setTraineeActive("u", "p", false);

        verify(traineeService).setTraineeActive("u", "p", false);
    }

    @Test
    void deleteTrainee_delegaEnTraineeService() {
        facade.deleteTrainee("u", "p");

        verify(traineeService).deleteTraineeProfile("u", "p");
    }

    @Test
    void updateTraineeTrainers_delegaEnTraineeService() {
        facade.updateTraineeTrainers("u", "p", List.of(1L, 2L));

        verify(traineeService).updateTraineeTrainers("u", "p", List.of(1L, 2L));
    }

    @Test
    void createTrainer_delegaEnTrainerService() {
        facade.createTrainer("Carlos", "Diaz", "FITNESS");

        verify(trainerService).createTrainerProfile("Carlos", "Diaz", "FITNESS");
    }

    @Test
    void listUnassignedTrainers_delegaEnTrainerService() {
        facade.listUnassignedTrainers("Ana.Lopez", "p");

        verify(trainerService).getUnassignedTrainers("Ana.Lopez", "p");
    }

    @Test
    void scheduleTraining_delegaEnTrainingService() {
        LocalDate date = LocalDate.of(2026, 9, 1);

        facade.scheduleTraining("u", "p", 1L, 2L, "Sesion", "CARDIO", date, 45);

        verify(trainingService).createTraining("u", "p", 1L, 2L, "Sesion", "CARDIO", date, 45);
    }

    @Test
    void listTraineeTrainings_delegaEnTrainingService() {
        LocalDate from = LocalDate.of(2026, 1, 1);

        facade.listTraineeTrainings("u", "p", from, null, "Carlos", "CARDIO");

        verify(trainingService).getTraineeTrainings("u", "p", from, null, "Carlos", "CARDIO");
    }

    @Test
    void listTrainings_delegaEnTrainingService() {
        facade.listTrainings("u", "p");

        verify(trainingService).getAllTrainings("u", "p");
    }

    @Test
    void updateTrainee_delegaEnTraineeService() {
        LocalDate dob = LocalDate.of(2000, 1, 1);

        facade.updateTrainee("u", "p", 1L, "Ana", "Lopez", dob, "Dir", true);

        verify(traineeService).updateTraineeProfile("u", "p", 1L, "Ana", "Lopez", dob, "Dir", true);
    }

    @Test
    void updateTrainer_delegaEnTrainerService() {
        facade.updateTrainer("u", "p", 1L, "Carlos", "Diaz", "YOGA", true);

        verify(trainerService).updateTrainerProfile("u", "p", 1L, "Carlos", "Diaz", "YOGA", true);
    }

    @Test
    void setTrainerActive_delegaEnTrainerService() {
        facade.setTrainerActive("u", "p", true);

        verify(trainerService).setTrainerActive("u", "p", true);
    }

    @Test
    void listTrainers_delegaEnTrainerService() {
        facade.listTrainers("u", "p");

        verify(trainerService).getAllTrainers("u", "p");
    }

    @Test
    void listTrainerTrainings_delegaEnTrainingService() {
        facade.listTrainerTrainings("u", "p", null, null, "Ana");

        verify(trainingService).getTrainerTrainings("u", "p", null, null, "Ana");
    }
}
