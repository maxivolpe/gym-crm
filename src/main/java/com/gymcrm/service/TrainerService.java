package com.gymcrm.service;

import com.gymcrm.domain.Trainer;
import com.gymcrm.domain.TrainingType;

import java.util.List;
import java.util.Optional;

public interface TrainerService {

    Trainer createTrainerProfile(String firstName, String lastName, TrainingType specialization);

    Trainer updateTrainerProfile(Long id, String firstName, String lastName,
                                  TrainingType specialization, boolean active);

    Optional<Trainer> getTrainerById(Long id);

    Optional<Trainer> getTrainerByUsername(String username);

    List<Trainer> getAllTrainers();
}
