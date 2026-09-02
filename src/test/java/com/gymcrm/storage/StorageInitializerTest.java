package com.gymcrm.storage;

import com.gymcrm.domain.Trainee;
import com.gymcrm.domain.Trainer;
import com.gymcrm.domain.Training;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StorageInitializerTest {

    @Test
    void postProcessAfterInitialization_cargaTraineesDelArchivo() {
        StorageInitializer initializer = new StorageInitializer(new ClassPathResource("data/test-data.txt"));
        Map<Long, Trainee> storage = new HashMap<>();

        initializer.postProcessAfterInitialization(storage, "traineeStorage");

        assertEquals(1, storage.size());
        Trainee loaded = storage.get(1L);
        assertEquals("Test.Trainee", loaded.getUsername());
        assertEquals("Test Address", loaded.getAddress());
    }

    @Test
    void postProcessAfterInitialization_cargaTrainersDelArchivo() {
        StorageInitializer initializer = new StorageInitializer(new ClassPathResource("data/test-data.txt"));
        Map<Long, Trainer> storage = new HashMap<>();

        initializer.postProcessAfterInitialization(storage, "trainerStorage");

        assertEquals(1, storage.size());
        assertEquals("Test.Trainer", storage.get(1L).getUsername());
    }

    @Test
    void postProcessAfterInitialization_cargaTrainingsDelArchivo() {
        StorageInitializer initializer = new StorageInitializer(new ClassPathResource("data/test-data.txt"));
        Map<Long, Training> storage = new HashMap<>();

        initializer.postProcessAfterInitialization(storage, "trainingStorage");

        assertEquals(1, storage.size());
        assertEquals("Test Training", storage.get(1L).getTrainingName());
    }

    @Test
    void postProcessAfterInitialization_ignoraBeansQueNoSonUnoDeLosTresStorages() {
        StorageInitializer initializer = new StorageInitializer(new ClassPathResource("data/test-data.txt"));
        Map<Long, Trainee> storage = new HashMap<>();

        Object result = initializer.postProcessAfterInitialization(storage, "algunOtroBeanCualquiera");

        assertTrue(storage.isEmpty());
        assertEquals(storage, result);
    }

    @Test
    void postProcessAfterInitialization_ignoraBeansQueNoSonUnMap() {
        StorageInitializer initializer = new StorageInitializer(new ClassPathResource("data/test-data.txt"));
        String notAMap = "no soy un mapa";

        Object result = initializer.postProcessAfterInitialization(notAMap, "traineeStorage");

        assertEquals(notAMap, result);
    }

    @Test
    void postProcessAfterInitialization_siElArchivoNoExiste_dejaElStorageVacioSinFallar() {
        StorageInitializer initializer =
                new StorageInitializer(new ClassPathResource("data/no-existe-este-archivo.txt"));
        Map<Long, Trainee> storage = new HashMap<>();

        initializer.postProcessAfterInitialization(storage, "traineeStorage");

        assertTrue(storage.isEmpty());
    }
}
