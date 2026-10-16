package com.gymcrm.mapper;

import com.gymcrm.domain.Trainee;
import com.gymcrm.domain.Trainer;
import com.gymcrm.domain.Training;
import com.gymcrm.domain.TrainingType;
import com.gymcrm.domain.User;
import com.gymcrm.dto.training.TraineeTrainingResponse;
import com.gymcrm.dto.training.TrainerTrainingResponse;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TrainingMapperTest {

    private Training sampleTraining() {
        Trainee trainee = new Trainee(new User("Ana", "Lopez", "Ana.Lopez", "pw", true),
                LocalDate.of(2000, 1, 1), "x");
        Trainer trainer = new Trainer(new User("Carlos", "Diaz", "Carlos.Diaz", "pw", true),
                new TrainingType("FITNESS"));
        return new Training(trainee, trainer, "Sesion", new TrainingType("FITNESS"),
                LocalDate.of(2026, 1, 15), 60);
    }

    @Test
    void toTraineeTrainingResponse_incluyeElNombreDelTrainer() {
        TraineeTrainingResponse response = TrainingMapper.toTraineeTrainingResponse(sampleTraining());

        assertEquals("Sesion", response.trainingName());
        assertEquals(LocalDate.of(2026, 1, 15), response.trainingDate());
        assertEquals("FITNESS", response.trainingType());
        assertEquals(60, response.trainingDuration());
        assertEquals("Carlos Diaz", response.trainerName());
    }

    @Test
    void toTrainerTrainingResponse_incluyeElNombreDelTrainee() {
        TrainerTrainingResponse response = TrainingMapper.toTrainerTrainingResponse(sampleTraining());

        assertEquals("Ana Lopez", response.traineeName());
        assertEquals("FITNESS", response.trainingType());
    }
}
