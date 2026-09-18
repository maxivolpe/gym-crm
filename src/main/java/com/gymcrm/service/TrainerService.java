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

    /** Busqueda SIN autenticar, para resolver una referencia a OTRO trainer (p. ej. al agendar un
     *  training o al asignarlo a un trainee) cuyas credenciales el llamador no tiene. El request en
     *  su conjunto sigue exigiendo autenticacion propia en el metodo que la invoca. */
    Optional<Trainer> findByUsername(String username);

    List<Trainer> getAllTrainers(String username, String password);

    /** Trainers activos que todavia no estan asignados al trainee indicado (requerimiento 17).
     *  {@code traineeUsername} es tambien la credencial que autentica. */
    List<Trainer> getUnassignedTrainers(String traineeUsername, String password);
}
