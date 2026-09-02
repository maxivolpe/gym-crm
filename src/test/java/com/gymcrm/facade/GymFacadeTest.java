package com.gymcrm.facade;

import com.gymcrm.domain.Trainee;
import com.gymcrm.domain.TrainingType;
import com.gymcrm.service.TraineeService;
import com.gymcrm.service.TrainerService;
import com.gymcrm.service.TrainingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * El Facade no tiene logica propia, solo delega: estos tests verifican exactamente eso, que
 * cada metodo publico llama al metodo correcto del Service correcto con los argumentos correctos.
 */
@ExtendWith(MockitoExtension.class)
class GymFacadeTest {

    @Mock
    private TraineeService traineeService;
    @Mock
    private TrainerService trainerService;
    @Mock
    private TrainingService trainingService;

    private GymFacade facade;

    @BeforeEach
    void setUp() {
        // Unico lugar del proyecto (fuera de GymFacade mismo) que arma el facade por
        // constructor, tal como lo hace Spring en runtime.
        facade = new GymFacade(traineeService, trainerService, trainingService);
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
    void deleteTrainee_delegaEnTraineeService() {
        facade.deleteTrainee(1L);

        verify(traineeService).deleteTraineeProfile(1L);
    }

    @Test
    void createTrainer_delegaEnTrainerService() {
        facade.createTrainer("Carlos", "Diaz", TrainingType.FITNESS);

        verify(trainerService).createTrainerProfile("Carlos", "Diaz", TrainingType.FITNESS);
    }

    @Test
    void scheduleTraining_delegaEnTrainingService() {
        LocalDate date = LocalDate.of(2026, 9, 1);

        facade.scheduleTraining(1L, 2L, "Sesion", TrainingType.CARDIO, date, 45);

        verify(trainingService).createTraining(1L, 2L, "Sesion", TrainingType.CARDIO, date, 45);
    }

    @Test
    void listTrainings_delegaEnTrainingService() {
        facade.listTrainings();

        verify(trainingService).getAllTrainings();
    }
}
