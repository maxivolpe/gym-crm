package com.gymcrm.dao;

import com.gymcrm.domain.Trainee;
import com.gymcrm.domain.Trainer;
import com.gymcrm.domain.Training;
import com.gymcrm.domain.TrainingType;
import com.gymcrm.domain.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DataJpaTest(showSql = false)
@Import(TrainingDaoImpl.class)
class TrainingDaoImplTest {

    @Autowired
    private TrainingDaoImpl dao;

    @Autowired
    private TestEntityManager em;

    private Trainee trainee;
    private Trainer trainer;
    private TrainingType type;

    @BeforeEach
    void setUp() {
        type = new TrainingType("TEST_CARDIO");
        em.persist(type);
        trainee = new Trainee(new User("Ana", "Lopez", "Ana.Training", "pw", true),
                LocalDate.of(2000, 1, 1), "addr");
        em.persist(trainee);
        trainer = new Trainer(new User("Carlos", "Diaz", "Carlos.Training", "pw", true), type);
        em.persist(trainer);
    }

    private Training training(String name, LocalDate date) {
        return new Training(trainee, trainer, name, type, date, 45);
    }

    @Test
    void create_persisteYAsignaId() {
        Training created = dao.create(training("Sesion de prueba", LocalDate.now()));

        assertNotNull(created.getId());
    }

    @Test
    void findById_devuelveElCreado() {
        Training created = dao.create(training("Sesion de prueba", LocalDate.now()));
        em.flush();
        em.clear();

        Training found = dao.findById(created.getId()).orElseThrow();
        assertEquals("Sesion de prueba", found.getTrainingName());
        assertEquals(trainee.getId(), found.getTrainee().getId());
    }

    @Test
    void findById_devuelveVacioSiNoExiste() {
        assertTrue(dao.findById(999_999L).isEmpty());
    }

    @Test
    void findAll_incluyeLosCreados() {
        Training a = dao.create(training("A", LocalDate.now()));
        Training b = dao.create(training("B", LocalDate.now()));

        var ids = dao.findAll().stream().map(Training::getId).toList();
        assertTrue(ids.contains(a.getId()));
        assertTrue(ids.contains(b.getId()));
    }

    @Test
    void findByTraineeCriteria_sinFiltros_devuelveTodosLosDelTrainee() {
        dao.create(training("Uno", LocalDate.of(2026, 3, 1)));
        dao.create(training("Dos", LocalDate.of(2026, 6, 1)));
        em.flush();
        em.clear();

        List<Training> result = dao.findByTraineeCriteria("Ana.Training", null, null, null, null);

        assertEquals(2, result.size());
    }

    @Test
    void findByTraineeCriteria_filtraPorRangoDeFechas() {
        dao.create(training("Marzo", LocalDate.of(2026, 3, 1)));
        dao.create(training("Junio", LocalDate.of(2026, 6, 1)));
        em.flush();
        em.clear();

        List<Training> result = dao.findByTraineeCriteria("Ana.Training",
                LocalDate.of(2026, 5, 1), LocalDate.of(2026, 12, 31), null, null);

        assertEquals(1, result.size());
        assertEquals("Junio", result.get(0).getTrainingName());
    }

    @Test
    void findByTraineeCriteria_filtraPorNombreDeTrainerYTipo() {
        dao.create(training("Con Carlos", LocalDate.of(2026, 3, 1)));
        em.flush();
        em.clear();

        assertEquals(1, dao.findByTraineeCriteria("Ana.Training", null, null, "carlos", "TEST_CARDIO").size());
        assertTrue(dao.findByTraineeCriteria("Ana.Training", null, null, "zzz", null).isEmpty());
        assertTrue(dao.findByTraineeCriteria("Ana.Training", null, null, null, "OTRO_TIPO").isEmpty());
    }

    @Test
    void findByTrainerCriteria_filtraPorNombreDeTrainee() {
        dao.create(training("Sesion", LocalDate.of(2026, 3, 1)));
        em.flush();
        em.clear();

        assertEquals(1, dao.findByTrainerCriteria("Carlos.Training", null, null, "ana").size());
        assertTrue(dao.findByTrainerCriteria("Carlos.Training", null, null, "nadie").isEmpty());
    }
}
