package com.gymcrm.service;

import com.gymcrm.domain.Trainer;

import java.util.List;
import java.util.Optional;

/**
 * Analogo a {@link TraineeService}: salvo {@link #createTrainerProfile}, todos los metodos
 * autentican primero (Nota 2). La especialidad llega como texto ("YOGA") y se resuelve contra el
 * catalogo {@code training_types}.
 */
public interface TrainerService {

    Trainer createTrainerProfile(String firstName, String lastName, String specializationName);

    Trainer updateTrainerProfile(String username, String password, Long id, String firstName,
                                  String lastName, String specializationName, boolean active);

    /** Activa o desactiva el propio perfil (requerimiento 12). No idempotente (Nota 6). */
    void setTrainerActive(String username, String password, boolean active);

    /** Perfil del propio usuario autenticado (requerimiento 5). */
    Optional<Trainer> getTrainerByUsername(String username, String password);

    /** Resuelve OTRO trainer por su username (p. ej. el de un training que se esta agendando o el que
     *  se asigna a un trainee), sin necesitar sus credenciales. {@code username}/{@code password} son
     *  las del que llama y se autentican ANTES de tocar la base: asi ninguna consulta corre sin
     *  autenticar y no se puede averiguar que usernames existen con credenciales invalidas. */
    Optional<Trainer> findByUsername(String username, String password, String targetUsername);

    List<Trainer> getAllTrainers(String username, String password);

    /** Trainers activos que todavia no estan asignados al trainee indicado (requerimiento 17).
     *  {@code traineeUsername} es tambien la credencial que autentica. */
    List<Trainer> getUnassignedTrainers(String traineeUsername, String password);
}
