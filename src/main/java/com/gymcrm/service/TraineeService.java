package com.gymcrm.service;

import com.gymcrm.domain.Trainee;
import com.gymcrm.domain.Trainer;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Logica de negocio de Trainee. Ningun metodo recibe credenciales: la Nota 2 (toda funcion salvo el
 * alta se ejecuta solo tras autenticar) la hace cumplir Spring Security ANTES de llegar aca, y la
 * pertenencia ("solo tu propio perfil") la verifica el controller con el usuario del token. Por
 * convencion del proyecto, {@code username} identifica al trainee sobre el que se opera.
 */
public interface TraineeService {

    /** Alta del perfil. Devuelve tambien el password generado en texto plano (en la entidad solo queda el hash). */
    Registered<Trainee> createTraineeProfile(String firstName, String lastName, LocalDate dateOfBirth, String address);

    Trainee updateTraineeProfile(Long id, String firstName, String lastName, LocalDate dateOfBirth,
                                 String address, boolean active);

    /** Activa o desactiva el perfil (requerimiento 11). No idempotente (Nota 6): si ya esta en el
     *  estado pedido, lanza excepcion. */
    void setTraineeActive(String username, boolean active);

    /** Hard delete del perfil por username; arrastra en cascada sus trainings (requerimiento 13, Nota 7). */
    void deleteTraineeProfile(String username);

    /** Perfil del trainee con ese username (requerimiento 6); vacio si no existe. */
    Optional<Trainee> getTraineeByUsername(String username);

    List<Trainee> getAllTrainees();

    /** Reemplaza la lista de trainers del trainee por la de los ids indicados (requerimiento 18).
     *  Devuelve la lista resultante. */
    List<Trainer> updateTraineeTrainers(String username, List<Long> trainerIds);
}
