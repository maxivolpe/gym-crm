package com.gymcrm.dao;

import com.gymcrm.domain.Trainee;
import com.gymcrm.domain.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DataJpaTest(showSql = false)
@Import(UserDaoImpl.class)
class UserDaoImplTest {

    @Autowired
    private UserDaoImpl dao;

    @Autowired
    private TestEntityManager em;

    @Test
    void findByUsername_encuentraUnUsuarioPersistido() {
        em.persist(new Trainee(new User("Ana", "Lopez", "Ana.Auth", "pw", true),
                LocalDate.of(2000, 1, 1), "addr"));

        User found = dao.findByUsername("Ana.Auth").orElseThrow();
        assertEquals("Ana", found.getFirstName());
        assertEquals("Lopez", found.getLastName());
    }

    @Test
    void findByUsername_devuelveVacioSiNoExiste() {
        assertTrue(dao.findByUsername("no.existe").isEmpty());
    }

    @Test
    void findByUsername_encuentraUnUsuarioSembrado() {
        assertTrue(dao.findByUsername("John.Doe").isPresent());
    }
}
