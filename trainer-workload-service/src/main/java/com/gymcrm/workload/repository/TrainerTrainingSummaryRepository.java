package com.gymcrm.workload.repository;

import com.gymcrm.workload.domain.TrainerTrainingSummary;
import org.springframework.data.repository.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Acceso a los resumenes de entrenamientos guardados en MongoDB (Task_NoSQL, punto 2: "repositorio que implementa la
 * busqueda y la actualizacion del documento por Username"). Spring Data genera la implementacion en tiempo de
 * ejecucion a partir de los nombres de los metodos.
 *
 * <p>Extiende {@link Repository} y no {@code MongoRepository} a proposito: expone SOLO lo que el servicio necesita
 * (buscar, guardar, buscar por nombre) y no el borrado ni el listado completo que trae la interfaz grande. Una
 * operacion que nadie necesita es una operacion que nadie puede usar mal.</p>
 *
 * <p><b>Buscar por username</b> es una consulta por {@code _id}: la mas barata de Mongo, porque el username es el id del
 * documento. <b>Actualizar</b> es {@link #save}: como el documento tiene {@code @Version}, Mongo lo reemplaza solo si
 * nadie lo cambio desde que se leyo; si alguien lo cambio, lanza
 * {@link org.springframework.dao.OptimisticLockingFailureException} (y el servicio reintenta con el documento fresco),
 * en vez de pisar en silencio el cambio ajeno. Guardar un trainer nuevo que otro hilo acaba de crear lanza
 * {@link org.springframework.dao.DuplicateKeyException}, por la misma razon.</p>
 */
public interface TrainerTrainingSummaryRepository extends Repository<TrainerTrainingSummary, String> {

    /** El resumen del trainer, o vacio si nunca se recibio un aviso de el. El username distingue mayusculas. */
    Optional<TrainerTrainingSummary> findByUsername(String username);

    /**
     * Inserta el resumen si es nuevo ({@code version} nula) o lo actualiza si ya existe, con control optimista de
     * concurrencia (ver la descripcion de la interfaz). Devuelve el documento guardado, con su version al dia.
     */
    TrainerTrainingSummary save(TrainerTrainingSummary summary);

    /**
     * Trainers con ese nombre y apellido EXACTOS (distingue mayusculas), ordenados por username. Es la consulta para la
     * que existe el indice compuesto {@code (firstName, lastName)}: pueden ser varios, porque dos trainers distintos
     * pueden llamarse igual.
     */
    List<TrainerTrainingSummary> findByFirstNameAndLastNameOrderByUsername(String firstName, String lastName);
}
