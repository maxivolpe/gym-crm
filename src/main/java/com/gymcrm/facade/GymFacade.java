package com.gymcrm.facade;

import com.gymcrm.domain.Trainee;
import com.gymcrm.domain.Trainer;
import com.gymcrm.domain.Training;
import com.gymcrm.domain.TrainingType;
import com.gymcrm.service.TraineeService;
import com.gymcrm.service.TrainerService;
import com.gymcrm.service.TrainingService;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;

/**
 * Patron Facade: punto de entrada unico y simple para el codigo cliente (la clase con main()),
 * que no necesita saber que por debajo hay tres Services distintos ni como se relacionan entre
 * si. Es tambien el unico bean del proyecto que el enunciado pide ensamblar por CONSTRUCTOR
 * (las tres dependencias son obligatorias para que el facade tenga sentido, asi que constructor
 * injection es ademas la eleccion correcta segun tu resumen: "constructor para obligatorias").
 */
@Component
public class GymFacade {

    private final TraineeService traineeService;
    private final TrainerService trainerService;
    private final TrainingService trainingService;

    public GymFacade(TraineeService traineeService, TrainerService trainerService,
                      TrainingService trainingService) {
        this.traineeService = traineeService;
        this.trainerService = trainerService;
        this.trainingService = trainingService;
    }

    public Trainee createTrainee(String firstName, String lastName, LocalDate dateOfBirth, String address) {
        return traineeService.createTraineeProfile(firstName, lastName, dateOfBirth, address);
    }

    public Trainee updateTrainee(Long id, String firstName, String lastName, LocalDate dateOfBirth,
                                  String address, boolean active) {
        return traineeService.updateTraineeProfile(id, firstName, lastName, dateOfBirth, address, active);
    }

    public void deleteTrainee(Long id) {
        traineeService.deleteTraineeProfile(id);
    }

    public List<Trainee> listTrainees() {
        return traineeService.getAllTrainees();
    }

    public Trainer createTrainer(String firstName, String lastName, TrainingType specialization) {
        return trainerService.createTrainerProfile(firstName, lastName, specialization);
    }

    public Trainer updateTrainer(Long id, String firstName, String lastName,
                                  TrainingType specialization, boolean active) {
        return trainerService.updateTrainerProfile(id, firstName, lastName, specialization, active);
    }

    public List<Trainer> listTrainers() {
        return trainerService.getAllTrainers();
    }

    public Training scheduleTraining(Long traineeId, Long trainerId, String trainingName,
                                      TrainingType trainingType, LocalDate trainingDate, int durationMinutes) {
        return trainingService.createTraining(traineeId, trainerId, trainingName, trainingType,
                trainingDate, durationMinutes);
    }

    public List<Training> listTrainings() {
        return trainingService.getAllTrainings();
    }
}
