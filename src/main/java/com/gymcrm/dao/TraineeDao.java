package com.gymcrm.dao;

import com.gymcrm.domain.Trainee;

import java.util.List;
import java.util.Optional;

/**
 * Contrato de acceso a datos para Trainee. Es una interfaz (y no directamente la clase Impl)
 * para que TraineeServiceImpl dependa de una abstraccion, no de una implementacion concreta
 * (Dependency Inversion Principle, la "D" de SOLID): manana el storage podria pasar a ser una
 * base de datos real y el Service no se enteraria.
 */
public interface TraineeDao {

    Trainee create(Trainee trainee);

    Trainee update(Trainee trainee);

    void delete(Long id);

    Optional<Trainee> findById(Long id);

    Optional<Trainee> findByUsername(String username);

    List<Trainee> findAll();

    boolean usernameExists(String username);

    /** Cantidad de trainees con el usuario activo (gauge {@code gymcrm.users.active}). */
    long countActive();
}
