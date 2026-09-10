package com.gymcrm.service;

import com.gymcrm.domain.Training;

import java.time.LocalDate;
import java.util.List;

/**
 * Agendar y consultar trainings. Todas las operaciones autentican primero (Nota 2): agendar un
 * training no es "crear un perfil", asi que no queda exceptuado.
 */
public interface TrainingService {

    Training createTraining(String username, String password, Long traineeId, Long trainerId,
                             String trainingName, String trainingTypeName, LocalDate trainingDate,
                             int trainingDurationMinutes);

    List<Training> getAllTrainings(String username, String password);

    /** Trainings del propio trainee filtrados por criterios opcionales: rango de fechas, nombre
     *  del trainer, nombre del tipo (requerimiento 14). */
    List<Training> getTraineeTrainings(String username, String password, LocalDate fromDate,
                                       LocalDate toDate, String trainerName, String trainingTypeName);

    /** Trainings del propio trainer filtrados por criterios opcionales: rango de fechas y nombre
     *  del trainee (requerimiento 15). */
    List<Training> getTrainerTrainings(String username, String password, LocalDate fromDate,
                                       LocalDate toDate, String traineeName);
}
