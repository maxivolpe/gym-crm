package com.gymcrm.mapper;

import com.gymcrm.domain.Training;
import com.gymcrm.dto.training.TraineeTrainingResponse;
import com.gymcrm.dto.training.TrainerTrainingResponse;

/** Entidad {@link Training} -> DTOs de respuesta de las dos listas de trainings (endpoints 12/13). */
public final class TrainingMapper {

    private TrainingMapper() {
    }

    public static TraineeTrainingResponse toTraineeTrainingResponse(Training training) {
        return new TraineeTrainingResponse(
                training.getTrainingName(),
                training.getTrainingDate(),
                training.getTrainingType().getName(),
                training.getTrainingDuration(),
                fullName(training.getTrainer().getUser().getFirstName(), training.getTrainer().getUser().getLastName()));
    }

    public static TrainerTrainingResponse toTrainerTrainingResponse(Training training) {
        return new TrainerTrainingResponse(
                training.getTrainingName(),
                training.getTrainingDate(),
                training.getTrainingType().getName(),
                training.getTrainingDuration(),
                fullName(training.getTrainee().getUser().getFirstName(), training.getTrainee().getUser().getLastName()));
    }

    private static String fullName(String firstName, String lastName) {
        return firstName + " " + lastName;
    }
}
