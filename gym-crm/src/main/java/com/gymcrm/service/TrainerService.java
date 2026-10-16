package com.gymcrm.service;

import com.gymcrm.domain.Trainer;

import java.util.List;
import java.util.Optional;

/**
 * Analogo a {@link TraineeService}: ningun metodo recibe credenciales (la autenticacion la resuelve
 * Spring Security antes de llegar aca). La especialidad llega como texto ("YOGA") y se resuelve
 * contra el catalogo {@code training_types}.
 */
public interface TrainerService {

    /** Alta del perfil. Devuelve tambien el password generado en texto plano (en la entidad solo queda el hash). */
    Registered<Trainer> createTrainerProfile(String firstName, String lastName, String specializationName);

    Trainer updateTrainerProfile(Long id, String firstName, String lastName, String specializationName,
                                 boolean active);

    /** Activa o desactiva el perfil (requerimiento 12). No idempotente (Nota 6). */
    void setTrainerActive(String username, boolean active);

    /** Perfil del trainer con ese username (requerimiento 5); vacio si no existe. */
    Optional<Trainer> getTrainerByUsername(String username);

    List<Trainer> getAllTrainers();

    /** Trainers activos que todavia no estan asignados al trainee indicado (requerimiento 17). */
    List<Trainer> getUnassignedTrainers(String traineeUsername);
}
