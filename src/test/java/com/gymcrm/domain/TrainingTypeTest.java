package com.gymcrm.domain;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TrainingTypeTest {

    /** Simula el id que asignaria Hibernate al persistir (el campo es privado y sin setter). */
    private static TrainingType withId(String name, Long id) {
        TrainingType type = new TrainingType(name);
        try {
            Field field = TrainingType.class.getDeclaredField("id");
            field.setAccessible(true);
            field.set(type, id);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        return type;
    }

    @Test
    void constructorYGetters() {
        TrainingType type = new TrainingType("YOGA");

        assertEquals("YOGA", type.getName());
        assertNull(type.getId());
    }

    @Test
    void equals_sinId_soloIgualASiMismo() {
        TrainingType a = new TrainingType("YOGA");
        TrainingType b = new TrainingType("YOGA");

        assertEquals(a, a);
        assertNotEquals(a, b);
    }

    @Test
    void equals_conMismoId_sonIguales() {
        TrainingType a = withId("YOGA", 1L);
        TrainingType b = withId("CARDIO", 1L);

        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
    }

    @Test
    void equals_conIdDistinto_noSonIguales() {
        assertNotEquals(withId("YOGA", 1L), withId("YOGA", 2L));
    }

    @Test
    void equals_conNullYConOtraClase() {
        TrainingType a = withId("YOGA", 1L);
        assertNotEquals(a, null);
        assertNotEquals(a, "no soy un TrainingType");
    }

    @Test
    void toString_incluyeNombre() {
        assertTrue(new TrainingType("YOGA").toString().contains("YOGA"));
    }
}
