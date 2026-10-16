package com.gymcrm.dao;

import com.gymcrm.domain.Trainer;

import java.util.List;
import java.util.Optional;

public interface TrainerDao {

    Trainer create(Trainer trainer);

    Trainer update(Trainer trainer);

    Optional<Trainer> findById(Long id);

    Optional<Trainer> findByUsername(String username);

    List<Trainer> findAll();

    boolean usernameExists(String username);

    /**
     * Trainers ACTIVOS que todavia no estan en la lista de trainers del trainee indicado
     * (requerimiento 17).
     */
    List<Trainer> findNotAssignedToTrainee(String traineeUsername);

    /** Cantidad de trainers con el usuario activo (gauge {@code gymcrm.users.active}). */
    long countActive();
}
