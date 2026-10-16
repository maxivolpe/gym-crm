package com.gymcrm.dao;

import com.gymcrm.domain.TrainingType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * El catalogo lo siembra {@code import.sql} (FITNESS, YOGA, ZUMBA, STRETCHING, RESISTANCE, CARDIO).
 */
@DataJpaTest(showSql = false)
@Import(TrainingTypeDaoImpl.class)
class TrainingTypeDaoImplTest {

    @Autowired
    private TrainingTypeDaoImpl dao;

    @Test
    void findByName_encuentraUnTipoDelCatalogo() {
        TrainingType yoga = dao.findByName("YOGA").orElseThrow();
        assertEquals("YOGA", yoga.getName());
    }

    @Test
    void findByName_devuelveVacioSiNoExiste() {
        assertTrue(dao.findByName("NO_EXISTE").isEmpty());
    }

    @Test
    void findById_encuentraPorId() {
        TrainingType byName = dao.findByName("CARDIO").orElseThrow();
        assertEquals("CARDIO", dao.findById(byName.getId()).orElseThrow().getName());
    }

    @Test
    void findAll_devuelveTodoElCatalogo() {
        var names = dao.findAll().stream().map(TrainingType::getName).toList();
        assertTrue(names.containsAll(java.util.List.of(
                "FITNESS", "YOGA", "ZUMBA", "STRETCHING", "RESISTANCE", "CARDIO")));
    }

    @Test
    void count_coincideConElTamanoDelCatalogo() {
        assertEquals(dao.findAll().size(), dao.count());
    }
}
