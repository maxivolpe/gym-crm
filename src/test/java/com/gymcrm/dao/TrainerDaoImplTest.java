package com.gymcrm.dao;

import com.gymcrm.domain.Trainer;
import com.gymcrm.domain.TrainingType;
import com.gymcrm.exception.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TrainerDaoImplTest {

    private TrainerDaoImpl dao;
    private Map<Long, Trainer> storage;

    @BeforeEach
    void setUp() {
        dao = new TrainerDaoImpl();
        storage = new HashMap<>();
        dao.setStorage(storage);
    }

    private Trainer newTrainer(String username) {
        return new Trainer("Carlos", "Diaz", username, "pass1234A", true, TrainingType.FITNESS);
    }

    @Test
    void create_asignaIdIncremental() {
        Trainer trainer = dao.create(newTrainer("Carlos.Diaz"));

        assertEquals(1L, trainer.getUserId());
    }

    @Test
    void update_sobreEntidadExistente_reemplazaLosDatos() {
        Trainer created = dao.create(newTrainer("Carlos.Diaz"));
        created.setSpecialization(TrainingType.YOGA);

        Trainer updated = dao.update(created);

        assertEquals(TrainingType.YOGA, updated.getSpecialization());
    }

    @Test
    void update_sobreEntidadInexistente_lanzaExcepcion() {
        Trainer ghost = newTrainer("Fantasma");
        ghost.setUserId(999L);

        assertThrows(EntityNotFoundException.class, () -> dao.update(ghost));
    }

    @Test
    void findByUsername_encuentraPorUsername() {
        dao.create(newTrainer("Carlos.Diaz"));

        assertTrue(dao.findByUsername("Carlos.Diaz").isPresent());
    }

    @Test
    void findAll_devuelveTodosLosCreados() {
        dao.create(newTrainer("Uno"));
        dao.create(newTrainer("Dos"));

        List<Trainer> all = dao.findAll();

        assertEquals(2, all.size());
    }

    @Test
    void usernameExists_reflejaElEstadoDelStorage() {
        dao.create(newTrainer("Carlos.Diaz"));

        assertTrue(dao.usernameExists("Carlos.Diaz"));
    }
}
