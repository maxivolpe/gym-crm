package com.gymcrm.service;

import com.gymcrm.domain.Training;
import com.gymcrm.domain.TrainingType;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface TrainingService {

    Training createTraining(Long traineeId, Long trainerId, String trainingName,
                             TrainingType trainingType, LocalDate trainingDate, int trainingDurationMinutes);

    Optional<Training> getTrainingById(Long id);

    List<Training> getAllTrainings();
}
