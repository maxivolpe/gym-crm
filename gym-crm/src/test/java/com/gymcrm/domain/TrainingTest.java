package com.gymcrm.domain;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TrainingTest {

    private TrainingType cardio() {
        return new TrainingType("CARDIO");
    }

    private Trainee trainee(long id) {
        Trainee t = new Trainee(new User("Ana", "Lopez", "Ana.Lopez", "pw", true),
                LocalDate.of(2000, 1, 1), "addr");
        t.setId(id);
        return t;
    }

    private Trainer trainer(long id) {
        Trainer t = new Trainer(new User("Carlos", "Diaz", "Carlos.Diaz", "pw", true), cardio());
        t.setId(id);
        return t;
    }

    @Test
    void constructorYGetters_devuelvenLosValoresCargados() {
        LocalDate date = LocalDate.of(2026, 5, 1);
        Training training = new Training(trainee(1L), trainer(2L), "Sesion", cardio(), date, 45);

        assertEquals(1L, training.getTrainee().getId());
        assertEquals(2L, training.getTrainer().getId());
        assertEquals("Sesion", training.getTrainingName());
        assertEquals("CARDIO", training.getTrainingType().getName());
        assertEquals(date, training.getTrainingDate());
        assertEquals(45, training.getTrainingDuration());
    }

    @Test
    void equals_dosTrainingsConElMismoId_sonIguales() {
        Training a = new Training();
        a.setId(10L);
        Training b = new Training();
        b.setId(10L);

        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
    }

    @Test
    void equals_trainingsConIdDistinto_noSonIguales() {
        Training a = new Training();
        a.setId(1L);
        Training b = new Training();
        b.setId(2L);

        assertNotEquals(a, b);
    }

    @Test
    void toString_incluyeLosCamposPrincipales() {
        Training training = new Training(trainee(1L), trainer(2L), "Sesion", cardio(),
                LocalDate.of(2026, 5, 1), 45);
        training.setId(7L);

        String text = training.toString();

        assertTrue(text.contains("Sesion"));
        assertTrue(text.contains("id=7"));
    }

    @Test
    void toString_conReferenciasNulas_noRompe() {
        String text = new Training().toString();

        assertTrue(text.contains("trainee=null"));
        assertTrue(text.contains("trainer=null"));
        assertTrue(text.contains("trainingType=null"));
    }

    @Test
    void setters_yGetters() {
        Training training = new Training();
        Trainee te = trainee(1L);
        Trainer tr = trainer(2L);
        TrainingType type = cardio();
        LocalDate date = LocalDate.of(2026, 5, 1);

        training.setId(5L);
        training.setTrainee(te);
        training.setTrainer(tr);
        training.setTrainingName("Sesion");
        training.setTrainingType(type);
        training.setTrainingDate(date);
        training.setTrainingDuration(30);

        assertEquals(5L, training.getId());
        assertEquals(te, training.getTrainee());
        assertEquals(tr, training.getTrainer());
        assertEquals("Sesion", training.getTrainingName());
        assertEquals(type, training.getTrainingType());
        assertEquals(date, training.getTrainingDate());
        assertEquals(30, training.getTrainingDuration());
    }

    @Test
    void equals_conObjetoNullYDeOtraClase() {
        Training a = new Training();
        a.setId(1L);

        assertNotEquals(a, null);
        assertNotEquals(a, "no soy un training");
        assertEquals(a, a);
    }
}
