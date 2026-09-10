package com.gymcrm.facade;

import com.gymcrm.domain.Trainee;
import com.gymcrm.domain.Trainer;
import com.gymcrm.domain.Training;
import com.gymcrm.domain.User;
import com.gymcrm.service.AuthenticationService;
import com.gymcrm.service.TraineeService;
import com.gymcrm.service.TrainerService;
import com.gymcrm.service.TrainingService;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;

/**
 * Patron Facade: punto de entrada unico y simple para el codigo cliente (ConsoleRunner).
 *
 * <p>Convencion de la Nota 2: el alta de perfiles no lleva credenciales; todo lo demas recibe
 * {@code username}/{@code password} y el servicio correspondiente autentica antes de actuar.
 * {@link #authenticate(String, String)} y {@link #changePassword(String, String, String)} exponen
 * la gestion de credenciales como funciones propias (requerimientos 3, 4, 7 y 8).</p>
 */
@Component
public class GymFacade {

    private final TraineeService traineeService;
    private final TrainerService trainerService;
    private final TrainingService trainingService;
    private final AuthenticationService authenticationService;

    public GymFacade(TraineeService traineeService, TrainerService trainerService,
                      TrainingService trainingService, AuthenticationService authenticationService) {
        this.traineeService = traineeService;
        this.trainerService = trainerService;
        this.trainingService = trainingService;
        this.authenticationService = authenticationService;
    }

    // --- Credenciales (requerimientos 3, 4, 7, 8) -------------------------------------------

    public User authenticate(String username, String password) {
        return authenticationService.authenticate(username, password);
    }

    public void changePassword(String username, String oldPassword, String newPassword) {
        authenticationService.changePassword(username, oldPassword, newPassword);
    }

    // --- Alta de perfiles (sin autenticacion, Nota 2) --------------------------------------

    public Trainee createTrainee(String firstName, String lastName, LocalDate dateOfBirth, String address) {
        return traineeService.createTraineeProfile(firstName, lastName, dateOfBirth, address);
    }

    public Trainer createTrainer(String firstName, String lastName, String specializationName) {
        return trainerService.createTrainerProfile(firstName, lastName, specializationName);
    }

    // --- Trainee: resto (exige autenticacion) --------------------------------------------------

    public Trainee updateTrainee(String username, String password, Long id, String firstName,
                                  String lastName, LocalDate dateOfBirth, String address, boolean active) {
        return traineeService.updateTraineeProfile(username, password, id, firstName, lastName,
                dateOfBirth, address, active);
    }

    public void setTraineeActive(String username, String password, boolean active) {
        traineeService.setTraineeActive(username, password, active);
    }

    public void deleteTrainee(String username, String password) {
        traineeService.deleteTraineeProfile(username, password);
    }

    public List<Trainee> listTrainees(String username, String password) {
        return traineeService.getAllTrainees(username, password);
    }

    public List<Trainer> updateTraineeTrainers(String username, String password, List<Long> trainerIds) {
        return traineeService.updateTraineeTrainers(username, password, trainerIds);
    }

    // --- Trainer: resto (exige autenticacion) ------------------------------------------------

    public Trainer updateTrainer(String username, String password, Long id, String firstName,
                                  String lastName, String specializationName, boolean active) {
        return trainerService.updateTrainerProfile(username, password, id, firstName, lastName,
                specializationName, active);
    }

    public void setTrainerActive(String username, String password, boolean active) {
        trainerService.setTrainerActive(username, password, active);
    }

    public List<Trainer> listTrainers(String username, String password) {
        return trainerService.getAllTrainers(username, password);
    }

    public List<Trainer> listUnassignedTrainers(String traineeUsername, String password) {
        return trainerService.getUnassignedTrainers(traineeUsername, password);
    }

    // --- Trainings (exige autenticacion) ---------------------------------------------------

    public Training scheduleTraining(String username, String password, Long traineeId, Long trainerId,
                                      String trainingName, String trainingTypeName, LocalDate trainingDate,
                                      int durationMinutes) {
        return trainingService.createTraining(username, password, traineeId, trainerId, trainingName,
                trainingTypeName, trainingDate, durationMinutes);
    }

    public List<Training> listTrainings(String username, String password) {
        return trainingService.getAllTrainings(username, password);
    }

    public List<Training> listTraineeTrainings(String username, String password, LocalDate fromDate,
                                               LocalDate toDate, String trainerName, String trainingTypeName) {
        return trainingService.getTraineeTrainings(username, password, fromDate, toDate, trainerName,
                trainingTypeName);
    }

    public List<Training> listTrainerTrainings(String username, String password, LocalDate fromDate,
                                               LocalDate toDate, String traineeName) {
        return trainingService.getTrainerTrainings(username, password, fromDate, toDate, traineeName);
    }
}
