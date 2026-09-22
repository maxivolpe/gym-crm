package com.gymcrm.service;

import com.gymcrm.domain.Trainee;
import com.gymcrm.domain.Trainer;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Salvo {@link #createTraineeProfile}, todos los metodos reciben {@code username}/{@code password}
 * y solo se ejecutan si esas credenciales autentican (Nota 2). Por convencion del proyecto, el
 * {@code username} identifica ademas al propio trainee sobre el que se opera.
 */
public interface TraineeService {

    Trainee createTraineeProfile(String firstName, String lastName, LocalDate dateOfBirth, String address);

    Trainee updateTraineeProfile(String username, String password, Long id, String firstName,
                                  String lastName, LocalDate dateOfBirth, String address, boolean active);

    /** Activa o desactiva el propio perfil (requerimiento 11). No idempotente (Nota 6): si ya
     *  esta en el estado pedido, lanza excepcion. */
    void setTraineeActive(String username, String password, boolean active);

    /** Hard delete del propio perfil por username; arrastra en cascada sus trainings
     *  (requerimiento 13, Nota 7). */
    void deleteTraineeProfile(String username, String password);

    /** Perfil del propio usuario autenticado (requerimiento 6). */
    Optional<Trainee> getTraineeByUsername(String username, String password);

    /** Resuelve OTRO trainee por su username (p. ej. el de un training que se esta agendando), sin
     *  necesitar sus credenciales. {@code username}/{@code password} son las del que llama y se
     *  autentican ANTES de tocar la base: asi ninguna consulta corre sin autenticar y no se puede
     *  averiguar que usernames existen con credenciales invalidas. */
    Optional<Trainee> findByUsername(String username, String password, String targetUsername);

    List<Trainee> getAllTrainees(String username, String password);

    /** Reemplaza la lista de trainers del propio trainee por la de los ids indicados
     *  (requerimiento 18). Devuelve la lista resultante. */
    List<Trainer> updateTraineeTrainers(String username, String password, List<Long> trainerIds);
}
