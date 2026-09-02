package com.gymcrm.domain;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TrainingTest {

    @Test
    void constructorYGetters_devuelvenLosValoresCargados() {
        LocalDate date = LocalDate.of(2026, 5, 1);
        Training training = new Training(1L, 2L, "Sesion", TrainingType.CARDIO, date, 45);

        assertEquals(1L, training.getTraineeId());
        assertEquals(2L, training.getTrainerId());
        assertEquals("Sesion", training.getTrainingName());
        assertEquals(TrainingType.CARDIO, training.getTrainingType());
        assertEquals(date, training.getTrainingDate());
        assertEquals(45, training.getTrainingDuration());
    }

    @Test
    void equals_dosTrainingsConElMismoId_sonIguales() {
        Training a = new Training();
        a.setTrainingId(10L);
        Training b = new Training();
        b.setTrainingId(10L);

        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
    }

    @Test
    void equals_trainingsConIdDistinto_noSonIguales() {
        Training a = new Training();
        a.setTrainingId(1L);
        Training b = new Training();
        b.setTrainingId(2L);

        assertNotEquals(a, b);
    }

    @Test
    void toString_incluyeLosCamposPrincipales() {
        Training training = new Training(1L, 2L, "Sesion", TrainingType.CARDIO, LocalDate.of(2026, 5, 1), 45);
        training.setTrainingId(7L);

        String text = training.toString();

        assertTrue(text.contains("Sesion"));
        assertTrue(text.contains("trainingId=7"));
    }
}
