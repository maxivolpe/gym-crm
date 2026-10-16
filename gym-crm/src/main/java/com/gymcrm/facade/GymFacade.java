package com.gymcrm.facade;

import com.gymcrm.domain.Trainee;
import com.gymcrm.domain.Trainer;
import com.gymcrm.domain.Training;
import com.gymcrm.security.jwt.IssuedToken;
import com.gymcrm.service.AuthenticationService;
import com.gymcrm.service.Registered;
import com.gymcrm.service.TraineeService;
import com.gymcrm.service.TrainerService;
import com.gymcrm.service.TrainingService;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;

/**
 * Patron Facade: punto de entrada unico y simple para el codigo cliente (ConsoleRunner).
 *
 * <p>Solo {@link #login(String, String)} y {@link #changePassword(String, String, String)} manejan
 * credenciales (requerimientos 3, 4, 7 y 8); el resto de las operaciones no las reciben: la
 * autenticacion de la Nota 2 la resuelve Spring Security en el borde HTTP, y la demo de consola corre
 * dentro del propio proceso, sin pasar por ahi.</p>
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

    public IssuedToken login(String username, String password) {
        return authenticationService.login(username, password);
    }

    public void changePassword(String username, String oldPassword, String newPassword) {
        authenticationService.changePassword(username, oldPassword, newPassword);
    }

    // --- Alta de perfiles (sin autenticacion, Nota 2) --------------------------------------

    public Registered<Trainee> createTrainee(String firstName, String lastName, LocalDate dateOfBirth,
                                             String address) {
        return traineeService.createTraineeProfile(firstName, lastName, dateOfBirth, address);
    }

    public Registered<Trainer> createTrainer(String firstName, String lastName, String specializationName) {
        return trainerService.createTrainerProfile(firstName, lastName, specializationName);
    }

    // --- Trainee ---------------------------------------------------------------------------------

    public Trainee updateTrainee(Long id, String firstName, String lastName, LocalDate dateOfBirth,
                                 String address, boolean active) {
        return traineeService.updateTraineeProfile(id, firstName, lastName, dateOfBirth, address, active);
    }

    public void setTraineeActive(String username, boolean active) {
        traineeService.setTraineeActive(username, active);
    }

    public void deleteTrainee(String username) {
        traineeService.deleteTraineeProfile(username);
    }

    public List<Trainee> listTrainees() {
        return traineeService.getAllTrainees();
    }

    public List<Trainer> updateTraineeTrainers(String username, List<Long> trainerIds) {
        return traineeService.updateTraineeTrainers(username, trainerIds);
    }

    // --- Trainer ---------------------------------------------------------------------------------

    public Trainer updateTrainer(Long id, String firstName, String lastName, String specializationName,
                                 boolean active) {
        return trainerService.updateTrainerProfile(id, firstName, lastName, specializationName, active);
    }

    public void setTrainerActive(String username, boolean active) {
        trainerService.setTrainerActive(username, active);
    }

    public List<Trainer> listTrainers() {
        return trainerService.getAllTrainers();
    }

    public List<Trainer> listUnassignedTrainers(String traineeUsername) {
        return trainerService.getUnassignedTrainers(traineeUsername);
    }

    // --- Trainings -------------------------------------------------------------------------------

    public Training scheduleTraining(String callerUsername, Long traineeId, Long trainerId, String trainingName,
                                     String trainingTypeName, LocalDate trainingDate, int durationMinutes) {
        return trainingService.createTraining(callerUsername, traineeId, trainerId, trainingName,
                trainingTypeName, trainingDate, durationMinutes);
    }

    public List<Training> listTrainings() {
        return trainingService.getAllTrainings();
    }

    public List<Training> listTraineeTrainings(String username, LocalDate fromDate, LocalDate toDate,
                                               String trainerName, String trainingTypeName) {
        return trainingService.getTraineeTrainings(username, fromDate, toDate, trainerName, trainingTypeName);
    }

    public List<Training> listTrainerTrainings(String username, LocalDate fromDate, LocalDate toDate,
                                               String traineeName) {
        return trainingService.getTrainerTrainings(username, fromDate, toDate, traineeName);
    }
}
