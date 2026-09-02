package com.gymcrm.dao;

import com.gymcrm.domain.Training;
import com.gymcrm.domain.TrainingType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TrainingDaoImplTest {

    private TrainingDaoImpl dao;
    private Map<Long, Training> storage;

    @BeforeEach
    void setUp() {
        dao = new TrainingDaoImpl();
        storage = new HashMap<>();
        dao.setStorage(storage);
    }

    private Training newTraining() {
        return new Training(1L, 1L, "Sesion de prueba", TrainingType.CARDIO, LocalDate.now(), 45);
    }

    @Test
    void create_asignaIdIncremental() {
        Training training = dao.create(newTraining());

        assertEquals(1L, training.getTrainingId());
    }

    @Test
    void findById_devuelveElCreado() {
        Training created = dao.create(newTraining());

        assertEquals(created, dao.findById(created.getTrainingId()).orElseThrow());
    }

    @Test
    void findById_devuelveVacioSiNoExiste() {
        assertTrue(dao.findById(999L).isEmpty());
    }

    @Test
    void findAll_devuelveTodosLosCreados() {
        dao.create(newTraining());
        dao.create(newTraining());

        List<Training> all = dao.findAll();

        assertEquals(2, all.size());
    }
}
