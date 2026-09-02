package com.gymcrm.dao;

import com.gymcrm.domain.Trainee;
import com.gymcrm.exception.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * No usamos Mockito aca: el storage es un simple HashMap, asi que probar contra una instancia
 * real es mas simple y mas fiel que mockearlo (test "sociable"). Cada test arranca con su propio
 * Map fresco en @BeforeEach para que sean independientes entre si (principio FIRST: Independent).
 */
class TraineeDaoImplTest {

    private TraineeDaoImpl dao;
    private Map<Long, Trainee> storage;

    @BeforeEach
    void setUp() {
        dao = new TraineeDaoImpl();
        storage = new HashMap<>();
        dao.setStorage(storage);
    }

    private Trainee newTrainee(String username) {
        return new Trainee("Ana", "Lopez", username, "pass1234A", true,
                LocalDate.of(2000, 1, 1), "Calle Falsa 123");
    }

    @Test
    void create_asignaIdsIncrementalesEmpezandoEnUno() {
        Trainee first = dao.create(newTrainee("Ana.Lopez"));
        Trainee second = dao.create(newTrainee("Ana.Lopez1"));

        assertEquals(1L, first.getUserId());
        assertEquals(2L, second.getUserId());
        assertEquals(2, storage.size());
    }

    @Test
    void create_continuaLaSecuenciaDespuesDeDatosPrecargados() {
        // Simula lo que hace StorageInitializer: el Map ya tiene datos ANTES de que el DAO
        // reciba el setter, con un id "alto" (5) en el medio de la carga.
        Trainee seeded = newTrainee("Seed.User");
        seeded.setUserId(5L);
        storage.put(5L, seeded);

        // El id sequence se calcula recien cuando se llama a setStorage, asi que hay que
        // reinvocarlo para simular la inyeccion ocurriendo DESPUES del seed (como pasa en runtime).
        dao.setStorage(storage);

        Trainee created = dao.create(newTrainee("Nuevo.User"));

        assertEquals(6L, created.getUserId());
    }

    @Test
    void update_sobreEntidadExistente_reemplazaLosDatos() {
        Trainee created = dao.create(newTrainee("Ana.Lopez"));
        created.setAddress("Nueva direccion 456");

        Trainee updated = dao.update(created);

        assertEquals("Nueva direccion 456", updated.getAddress());
        assertEquals("Nueva direccion 456", storage.get(created.getUserId()).getAddress());
    }

    @Test
    void update_sobreEntidadInexistente_lanzaExcepcion() {
        Trainee ghost = newTrainee("Fantasma");
        ghost.setUserId(999L);

        assertThrows(EntityNotFoundException.class, () -> dao.update(ghost));
    }

    @Test
    void delete_removeLaEntidadDelStorage() {
        Trainee created = dao.create(newTrainee("Ana.Lopez"));

        dao.delete(created.getUserId());

        assertTrue(storage.isEmpty());
    }

    @Test
    void delete_sobreIdInexistente_lanzaExcepcion() {
        assertThrows(EntityNotFoundException.class, () -> dao.delete(123L));
    }

    @Test
    void findById_devuelveVacioSiNoExiste() {
        assertTrue(dao.findById(42L).isEmpty());
    }

    @Test
    void findByUsername_encuentraPorUsername() {
        Trainee created = dao.create(newTrainee("Ana.Lopez"));

        assertEquals(created.getUserId(), dao.findByUsername("Ana.Lopez").orElseThrow().getUserId());
    }

    @Test
    void findAll_devuelveTodosLosCreados() {
        dao.create(newTrainee("Uno"));
        dao.create(newTrainee("Dos"));

        List<Trainee> all = dao.findAll();

        assertEquals(2, all.size());
    }

    @Test
    void usernameExists_reflejaElEstadoDelStorage() {
        assertFalse(dao.usernameExists("Ana.Lopez"));

        dao.create(newTrainee("Ana.Lopez"));

        assertTrue(dao.usernameExists("Ana.Lopez"));
    }
}
