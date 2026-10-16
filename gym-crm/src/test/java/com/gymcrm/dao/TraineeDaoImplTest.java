package com.gymcrm.dao;

import com.gymcrm.domain.Trainee;
import com.gymcrm.domain.Trainer;
import com.gymcrm.domain.Training;
import com.gymcrm.domain.TrainingType;
import com.gymcrm.domain.User;
import com.gymcrm.exception.EntityNotFoundException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Test de "slice" de persistencia: {@code @DataJpaTest} levanta solo la capa JPA (EntityManager +
 * Hibernate sobre una H2 embebida) y envuelve cada test en una transaccion que hace rollback al
 * final. {@code @Import} suma el {@code @Repository} bajo prueba, que no entra en el slice por
 * defecto. Las aserciones son tolerantes a las filas que siembra {@code import.sql}.
 */
@DataJpaTest(showSql = false)
@Import(TraineeDaoImpl.class)
class TraineeDaoImplTest {

    @Autowired
    private TraineeDaoImpl dao;

    @Autowired
    private TestEntityManager em;

    private Trainee newTrainee(String username) {
        return new Trainee(new User("Ana", "Lopez", username, "pass1234A", true),
                LocalDate.of(2000, 1, 1), "Calle Falsa 123");
    }

    @Test
    void create_persisteYAsignaId() {
        Trainee created = dao.create(newTrainee("Ana.Lopez"));

        assertNotNull(created.getId());
        assertNotNull(created.getUser().getId());
        assertTrue(dao.findById(created.getId()).isPresent());
    }

    @Test
    void update_persisteElNuevoValorTrasRecargar() {
        Trainee created = dao.create(newTrainee("Ana.Update"));
        created.setAddress("Nueva direccion 456");

        dao.update(created);
        em.flush();
        em.clear();

        Trainee reloaded = dao.findById(created.getId()).orElseThrow();
        assertEquals("Nueva direccion 456", reloaded.getAddress());
    }

    @Test
    void update_sobreEntidadInexistente_lanzaExcepcion() {
        Trainee ghost = newTrainee("Fantasma");
        ghost.setId(999_999L);

        assertThrows(EntityNotFoundException.class, () -> dao.update(ghost));
    }

    @Test
    void delete_removeLaEntidad() {
        Trainee created = dao.create(newTrainee("Ana.Delete"));
        Long id = created.getId();

        dao.delete(id);
        em.flush();
        em.clear();

        assertTrue(dao.findById(id).isEmpty());
    }

    /**
     * Cubre explicitamente el criterio "Trainee info is accurately deleted using a cascade
     * delete operation": no alcanza con que desaparezca la fila de trainees, tienen que
     * desaparecer tambien sus trainings y su user (Nota 7).
     */
    @Test
    void delete_borraEnCascadaLosTrainingsYLaFilaDeUsers() {
        Trainee created = dao.create(newTrainee("Ana.Cascade"));
        Long userId = created.getUser().getId();
        Long traineeId = created.getId();

        TrainingType type = new TrainingType("TEST_CASCADE_TYPE");
        em.persist(type);
        Trainer trainer = new Trainer(new User("Carlos", "Diaz", "Carlos.Cascade", "pw", true), type);
        em.persist(trainer);
        Long trainerId = trainer.getId();

        // Se recarga el trainee (en vez de reusar 'created') y se limpia el contexto despues de
        // armar el grafo: asi dao.delete() cascadea sobre el estado REAL persistido, igual que en
        // produccion, y no sobre objetos Java todavia a medio enlazar en la misma transaccion.
        Trainee managed = em.find(Trainee.class, traineeId);
        managed.getTrainers().add(trainer);   // fila en trainees_trainers
        Training training = new Training(managed, trainer, "Sesion", type, LocalDate.now(), 30);
        em.persist(training);
        em.flush();
        em.clear();
        Long trainingId = training.getId();

        dao.delete(traineeId);
        em.flush();
        em.clear();

        assertTrue(dao.findById(traineeId).isEmpty(), "el trainee ya no existe");
        assertNull(em.find(Training.class, trainingId), "el training se borro en cascada");
        assertNull(em.find(User.class, userId), "la fila de users se borro (cascade ALL + orphanRemoval)");
        // el trainer NO se borra: la cascada es unidireccional, solo hacia lo que "pertenece" al trainee
        assertNotNull(em.find(Trainer.class, trainerId));
    }

    @Test
    void delete_sobreIdInexistente_lanzaExcepcion() {
        assertThrows(EntityNotFoundException.class, () -> dao.delete(999_999L));
    }

    @Test
    void findByUsername_encuentraPorUsername() {
        Trainee created = dao.create(newTrainee("Ana.FindByUser"));

        Trainee found = dao.findByUsername("Ana.FindByUser").orElseThrow();
        assertEquals(created.getId(), found.getId());
    }

    @Test
    void findAll_incluyeLosCreados() {
        Trainee a = dao.create(newTrainee("Ana.All1"));
        Trainee b = dao.create(newTrainee("Ana.All2"));

        var ids = dao.findAll().stream().map(Trainee::getId).toList();
        assertTrue(ids.contains(a.getId()));
        assertTrue(ids.contains(b.getId()));
    }

    @Test
    void usernameExists_reflejaElEstadoDeLaTabla() {
        assertFalse(dao.usernameExists("Ana.NoExiste"));

        dao.create(newTrainee("Ana.Exists"));

        assertTrue(dao.usernameExists("Ana.Exists"));
    }

    @Test
    void countActive_cuentaSoloLosTraineesConUsuarioActivo() {
        long before = dao.countActive();
        dao.create(newTrainee("Ana.Activa"));
        Trainee inactiva = newTrainee("Ana.Inactiva");
        inactiva.getUser().setActive(false);
        dao.create(inactiva);
        em.flush();

        assertEquals(before + 1, dao.countActive());
    }
}
