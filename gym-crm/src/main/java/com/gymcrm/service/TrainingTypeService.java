package com.gymcrm.service;

import com.gymcrm.domain.TrainingType;

import java.util.List;

/**
 * Catalogo de tipos de entrenamiento (Nota 12: lista constante, no se crea ni se actualiza desde
 * la aplicacion). A diferencia de {@link com.gymcrm.dao.TrainingTypeDao} (usado internamente por
 * TraineeService/TrainerService para resolver un nombre), este service existe para el endpoint
 * REST "Get Training Types"; que esa consulta exija autenticacion (Nota 3) lo resuelve Spring Security.
 */
public interface TrainingTypeService {

    List<TrainingType> getAllTrainingTypes();
}
