package com.gymcrm.dao;

import com.gymcrm.domain.Trainee;
import com.gymcrm.domain.Trainer;
import com.gymcrm.domain.TrainingType;
import com.gymcrm.domain.User;
import com.gymcrm.exception.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DataJpaTest(showSql = false)
@Import(TrainerDaoImpl.class)
class TrainerDaoImplTest {

    @Autowired
    private TrainerDaoImpl dao;

    @Autowired
    private TestEntityManager em;

    private TrainingType fitness;

    @BeforeEach
    void setUp() {
        fitness = new TrainingType("TEST_FITNESS");
        em.persist(fitness);
    }

    private Trainer newTrainer(String username) {
        return new Trainer(new User("Carlos", "Diaz", username, "pass1234A", true), fitness);
    }

    @Test
    void create_persisteYAsignaId() {
        Trainer created = dao.create(newTrainer("Carlos.Diaz"));

        assertNotNull(created.getId());
        assertTrue(dao.findById(created.getId()).isPresent());
    }

    @Test
    void update_persisteElNuevoValorTrasRecargar() {
        Trainer created = dao.create(newTrainer("Carlos.Update"));
        TrainingType yoga = new TrainingType("TEST_YOGA");
        em.persist(yoga);
        created.setSpecialization(yoga);

        dao.update(created);
        em.flush();
        em.clear();

        Trainer reloaded = dao.findById(created.getId()).orElseThrow();
        assertEquals("TEST_YOGA", reloaded.getSpecialization().getName());
    }

    @Test
    void update_sobreEntidadInexistente_lanzaExcepcion() {
        Trainer ghost = newTrainer("Fantasma");
        ghost.setId(999_999L);

        assertThrows(EntityNotFoundException.class, () -> dao.update(ghost));
    }

    @Test
    void findByUsername_encuentraPorUsername() {
        Trainer created = dao.create(newTrainer("Carlos.FindByUser"));

        Trainer found = dao.findByUsername("Carlos.FindByUser").orElseThrow();
        assertEquals(created.getId(), found.getId());
    }

    @Test
    void usernameExists_reflejaElEstadoDeLaTabla() {
        dao.create(newTrainer("Carlos.Exists"));

        assertTrue(dao.usernameExists("Carlos.Exists"));
    }

    @Test
    void findAll_incluyeLosCreados() {
        Trainer a = dao.create(newTrainer("Carlos.All1"));
        Trainer b = dao.create(newTrainer("Carlos.All2"));

        var ids = dao.findAll().stream().map(Trainer::getId).toList();
        assertTrue(ids.contains(a.getId()));
        assertTrue(ids.contains(b.getId()));
    }

    @Test
    void findNotAssignedToTrainee_excluyeLosYaAsignadosEIncluyeElResto() {
        Trainer asignado = dao.create(newTrainer("Carlos.Asignado"));
        Trainer libre = dao.create(newTrainer("Carlos.Libre"));

        Trainee trainee = new Trainee(new User("Ana", "Lopez", "Ana.NotAssigned", "pw", true),
                LocalDate.of(2000, 1, 1), "addr");
        trainee.getTrainers().add(asignado);
        em.persist(trainee);
        em.flush();
        em.clear();

        List<Long> ids = dao.findNotAssignedToTrainee("Ana.NotAssigned").stream()
                .map(Trainer::getId).toList();

        assertTrue(ids.contains(libre.getId()));
        assertFalse(ids.contains(asignado.getId()));
    }

    @Test
    void findNotAssignedToTrainee_excluyeTrainersInactivos() {
        Trainer inactivo = new Trainer(new User("Zoe", "Inactiva", "Zoe.Inactiva", "pw", false), fitness);
        dao.create(inactivo);
        em.flush();
        em.clear();

        List<Long> ids = dao.findNotAssignedToTrainee("trainee.sin.trainers").stream()
                .map(Trainer::getId).toList();

        assertFalse(ids.contains(inactivo.getId()));
    }

    @Test
    void countActive_cuentaSoloLosTrainersConUsuarioActivo() {
        long before = dao.countActive();
        dao.create(newTrainer("Carlos.Activo"));
        dao.create(new Trainer(new User("Zoe", "Baja", "Zoe.Baja", "pw", false), fitness));
        em.flush();

        assertEquals(before + 1, dao.countActive());
    }
}
