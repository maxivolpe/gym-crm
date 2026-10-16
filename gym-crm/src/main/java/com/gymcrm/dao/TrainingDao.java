package com.gymcrm.dao;

import com.gymcrm.domain.Training;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface TrainingDao {

    Training create(Training training);

    Optional<Training> findById(Long id);

    List<Training> findAll();

    /**
     * Trainings de un trainee filtrados por criterios OPCIONALES (requerimiento 14): rango de
     * fechas, nombre del trainer (contiene, sobre "nombre apellido") y nombre del tipo. Cualquier
     * parametro {@code null} / en blanco se ignora.
     */
    List<Training> findByTraineeCriteria(String traineeUsername, LocalDate fromDate, LocalDate toDate,
                                         String trainerName, String trainingTypeName);

    /**
     * Trainings de un trainer filtrados por criterios OPCIONALES (requerimiento 15): rango de
     * fechas y nombre del trainee (contiene, sobre "nombre apellido").
     */
    List<Training> findByTrainerCriteria(String trainerUsername, LocalDate fromDate, LocalDate toDate,
                                         String traineeName);
}
