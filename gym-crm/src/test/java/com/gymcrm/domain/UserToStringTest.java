package com.gymcrm.domain;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@code User.toString()} es lo que termina en cualquier {@code log.info("{}", trainee)}: este
 * test es la garantia concreta de que el criterio "el logging no debe contener datos sensibles"
 * no se rompe por accidente. Con la composicion ({@code Trainee} tiene un {@code User}),
 * {@code Trainee.toString()} incluye {@code user}, asi que el enmascarado tiene que sobrevivir
 * tambien por esa via. De paso cubre {@code equals}/{@code hashCode}/setters de {@code User}.
 */
class UserToStringTest {

    @Test
    void toString_nuncaExponeElPasswordReal() {
        User user = new User("Ana", "Lopez", "Ana.Lopez", "s3cr3tPassword", true);
        Trainee trainee = new Trainee(user, LocalDate.of(2000, 1, 1), "Direccion");

        assertFalse(user.toString().contains("s3cr3tPassword"));
        assertTrue(user.toString().contains("****"));
        assertFalse(trainee.toString().contains("s3cr3tPassword"));
    }

    @Test
    void setters_yGetters() {
        User user = new User();
        user.setId(3L);
        user.setFirstName("Ana");
        user.setLastName("Lopez");
        user.setUsername("Ana.Lopez");
        user.setPassword("pw");
        user.setActive(true);

        assertEquals(3L, user.getId());
        assertEquals("Ana", user.getFirstName());
        assertEquals("Lopez", user.getLastName());
        assertEquals("Ana.Lopez", user.getUsername());
        assertEquals("pw", user.getPassword());
        assertTrue(user.isActive());
    }

    @Test
    void equals_porId_null_soloIgualASiMismo() {
        User a = new User();
        a.setId(1L);
        User b = new User();
        b.setId(1L);
        User c = new User();
        c.setId(2L);
        User sinId = new User();

        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
        assertNotEquals(a, c);
        assertNotEquals(a, sinId);
        assertNotEquals(sinId, new User());
        assertNotEquals(a, null);
        assertNotEquals(a, "otra cosa");
    }

    @Test
    void equals_dosTraineesConElMismoId_sonIguales() {
        Trainee a = new Trainee();
        a.setId(1L);
        Trainee b = new Trainee();
        b.setId(1L);

        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
    }

    @Test
    void equals_unTraineeYUnTrainerConElMismoId_noSonIguales() {
        Trainee trainee = new Trainee();
        trainee.setId(1L);
        Trainer trainer = new Trainer();
        trainer.setId(1L);

        assertNotEquals(trainee, trainer);
    }
}
