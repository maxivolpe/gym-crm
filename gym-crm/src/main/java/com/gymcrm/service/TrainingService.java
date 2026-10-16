package com.gymcrm.service;

import com.gymcrm.domain.Training;

import java.time.LocalDate;
import java.util.List;

/**
 * Agendar y consultar trainings. La autenticacion (Nota 2) la resuelve Spring Security antes de
 * llegar aca; lo que si recibe {@code createTraining} es el username de quien llama, porque agendar
 * tiene una regla de pertenencia.
 */
public interface TrainingService {

    /**
     * Agenda un training. {@code callerUsername} es el usuario autenticado que agenda, y tiene que
     * ser el trainee o el trainer de ese training: cualquier otro usuario, aun autenticado, recibe
     * {@link com.gymcrm.exception.AccessDeniedException}.
     */
    Training createTraining(String callerUsername, Long traineeId, Long trainerId, String trainingName,
                            String trainingTypeName, LocalDate trainingDate, int trainingDurationMinutes);

    List<Training> getAllTrainings();

    /** Trainings del trainee indicado filtrados por criterios opcionales: rango de fechas, nombre
     *  del trainer, nombre del tipo (requerimiento 14). */
    List<Training> getTraineeTrainings(String username, LocalDate fromDate, LocalDate toDate,
                                       String trainerName, String trainingTypeName);

    /** Trainings del trainer indicado filtrados por criterios opcionales: rango de fechas y nombre
     *  del trainee (requerimiento 15). */
    List<Training> getTrainerTrainings(String username, LocalDate fromDate, LocalDate toDate,
                                       String traineeName);
}
