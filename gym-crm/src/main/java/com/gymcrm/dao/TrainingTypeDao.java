package com.gymcrm.dao;

import com.gymcrm.domain.TrainingType;

import java.util.List;
import java.util.Optional;

/**
 * Acceso de SOLO LECTURA al catalogo {@code training_types} (Nota 12: la lista es constante y no
 * se actualiza desde la aplicacion). Los servicios lo usan para resolver el nombre de un tipo
 * ("YOGA") a la entidad {@link TrainingType} gestionada antes de asociarla a un Trainer o Training.
 */
public interface TrainingTypeDao {

    Optional<TrainingType> findById(Long id);

    Optional<TrainingType> findByName(String name);

    List<TrainingType> findAll();

    /** Tamaño del catalogo; lo usa el health indicator para detectar una base sin sembrar. */
    long count();
}
