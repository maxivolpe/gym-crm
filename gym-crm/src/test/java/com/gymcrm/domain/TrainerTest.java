package com.gymcrm.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TrainerTest {

    private Trainer newTrainer() {
        return new Trainer(new User("Carlos", "Diaz", "Carlos.Diaz", "s3cr3t", true),
                new TrainingType("FITNESS"));
    }

    @Test
    void constructorYGetters() {
        Trainer trainer = newTrainer();

        assertEquals("Carlos.Diaz", trainer.getUser().getUsername());
        assertEquals("FITNESS", trainer.getSpecialization().getName());
        assertTrue(trainer.getTrainees().isEmpty());
    }

    @Test
    void setters() {
        Trainer trainer = new Trainer();
        User user = new User("A", "B", "a.b", "pw", true);
        TrainingType yoga = new TrainingType("YOGA");

        trainer.setId(9L);
        trainer.setUser(user);
        trainer.setSpecialization(yoga);

        assertEquals(9L, trainer.getId());
        assertSame(user, trainer.getUser());
        assertSame(yoga, trainer.getSpecialization());
    }

    @Test
    void equals_yHashCode_porId() {
        Trainer a = new Trainer();
        a.setId(1L);
        Trainer b = new Trainer();
        b.setId(1L);
        Trainer c = new Trainer();
        c.setId(2L);
        Trainer sinId = new Trainer();

        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
        assertNotEquals(a, c);
        assertNotEquals(a, sinId);
        assertNotEquals(sinId, new Trainer());
    }

    @Test
    void toString_noExponeElPassword() {
        String text = newTrainer().toString();

        assertTrue(text.contains("FITNESS"));
        assertFalse(text.contains("s3cr3t"));
    }
}
