package com.gymcrm.service;

import com.gymcrm.domain.Trainee;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface TraineeService {

    Trainee createTraineeProfile(String firstName, String lastName, LocalDate dateOfBirth, String address);

    Trainee updateTraineeProfile(Long id, String firstName, String lastName, LocalDate dateOfBirth,
                                  String address, boolean active);

    void deleteTraineeProfile(Long id);

    Optional<Trainee> getTraineeById(Long id);

    Optional<Trainee> getTraineeByUsername(String username);

    List<Trainee> getAllTrainees();
}
