package com.gymcrm.domain;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

/**
 * User.toString() es lo que termina en cualquier log.info("{}", trainee): este test es la
 * garantia concreta de que el criterio "el logging no debe contener datos sensibles" no se
 * rompe por accidente si alguien edita la clase mas adelante.
 */
class UserToStringTest {

    @Test
    void toString_nuncaExponeElPasswordReal() {
        Trainee trainee = new Trainee("Ana", "Lopez", "Ana.Lopez", "s3cr3tPassword", true,
                LocalDate.of(2000, 1, 1), "Direccion");

        String text = trainee.toString();

        assertFalse(text.contains("s3cr3tPassword"));
    }

    @Test
    void equals_dosTraineesConElMismoUserId_sonIguales() {
        Trainee a = new Trainee();
        a.setUserId(1L);
        Trainee b = new Trainee();
        b.setUserId(1L);

        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
    }

    @Test
    void equals_unTraineeYUnTrainerConElMismoUserId_noSonIguales() {
        // Trainee y Trainer son namespaces de id distintos: comparten superclase pero no
        // deberian nunca considerarse "el mismo objeto" solo por compartir userId.
        Trainee trainee = new Trainee();
        trainee.setUserId(1L);
        Trainer trainer = new Trainer();
        trainer.setUserId(1L);

        assertNotEquals(trainee, trainer);
    }
}
