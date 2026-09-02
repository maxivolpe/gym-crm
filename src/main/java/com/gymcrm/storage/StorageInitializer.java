package com.gymcrm.storage;

import com.gymcrm.domain.Trainee;
import com.gymcrm.domain.Trainer;
import com.gymcrm.domain.Training;
import com.gymcrm.domain.TrainingType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Map;
import java.util.function.Function;

/**
 * Implementa el requisito "inicializar el storage con datos precargados desde un archivo al
 * arrancar la aplicacion, usando bean post-processing features".
 *
 * <p>Un {@link BeanPostProcessor} es un bean especial de Spring al que el contenedor le pasa,
 * literalmente, TODOS los demas beans justo despues de crearlos (en postProcessAfterInitialization),
 * dandole la oportunidad de inspeccionarlos o modificarlos antes de entregarlos a quien los pidio.
 * Aca lo usamos para interceptar especificamente los 3 Maps de StorageConfig (los identificamos
 * por su nombre de bean) y volcarles el contenido del archivo semilla antes de que cualquier DAO
 * llegue a usarlos.</p>
 *
 * <p>Por que esto funciona sin importar el orden de creacion de los beans: cuando un DAO pide
 * (via @Autowired) su Map, Spring primero completa el ciclo de vida COMPLETO de ese Map —
 * creacion + post-processing incluido — y recien despues se lo entrega al DAO. O sea que el DAO
 * jamas puede ver el Map "a medio cargar".</p>
 */
@Component
public class StorageInitializer implements BeanPostProcessor {

    private static final Logger log = LoggerFactory.getLogger(StorageInitializer.class);
    private static final String COMMENT_PREFIX = "#";
    private static final String FIELD_SEPARATOR = ";";

    private final Resource dataFile;

    /**
     * El valor de storage.data.file (definido en application.properties, el "archivo de
     * propiedades externo" del enunciado) llega aca como String con un prefijo tipo
     * "classpath:...". Spring sabe convertir automaticamente ese String a un {@link Resource}
     * (una abstraccion que funciona igual ya sea el archivo este en el classpath, en disco o en
     * una URL), asi que ni siquiera necesitamos parsear el path a mano.
     */
    public StorageInitializer(@Value("${storage.data.file}") Resource dataFile) {
        this.dataFile = dataFile;
    }

    @Override
    public Object postProcessAfterInitialization(Object bean, String beanName) throws BeansException {
        if (!(bean instanceof Map<?, ?> map)) {
            return bean;
        }
        switch (beanName) {
            case "traineeStorage" -> loadInto(map, "TRAINEE", this::parseTrainee);
            case "trainerStorage" -> loadInto(map, "TRAINER", this::parseTrainer);
            case "trainingStorage" -> loadInto(map, "TRAINING", this::parseTraining);
            default -> { /* no es uno de nuestros storages, no tocarlo */ }
        }
        return bean;
    }

    @SuppressWarnings("unchecked")
    private <T> void loadInto(Map<?, ?> rawMap, String recordType,
                               Function<String[], IdAndEntity<T>> parser) {
        Map<Long, T> storage = (Map<Long, T>) rawMap;
        if (!dataFile.exists()) {
            log.warn("Archivo de datos semilla no encontrado ({}), el storage arranca vacio", dataFile);
            return;
        }
        int loaded = 0;
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(dataFile.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                line = line.strip();
                if (line.isEmpty() || line.startsWith(COMMENT_PREFIX)) {
                    continue;
                }
                String[] fields = line.split(FIELD_SEPARATOR);
                if (!fields[0].equals(recordType)) {
                    continue;
                }
                IdAndEntity<T> parsed = parser.apply(fields);
                storage.put(parsed.id(), parsed.entity());
                loaded++;
            }
        } catch (IOException e) {
            log.error("No se pudo leer el archivo de datos semilla {}", dataFile, e);
            return;
        }
        log.info("Storage '{}' precargado con {} registros desde {}", recordType, loaded, dataFile);
    }

    // fields: TRAINEE;id;firstName;lastName;username;password;active;dateOfBirth;address
    private IdAndEntity<Trainee> parseTrainee(String[] f) {
        Long id = Long.valueOf(f[1]);
        Trainee trainee = new Trainee(f[2], f[3], f[4], f[5], Boolean.parseBoolean(f[6]),
                LocalDate.parse(f[7]), f[8]);
        trainee.setUserId(id);
        return new IdAndEntity<>(id, trainee);
    }

    // fields: TRAINER;id;firstName;lastName;username;password;active;specialization
    private IdAndEntity<Trainer> parseTrainer(String[] f) {
        Long id = Long.valueOf(f[1]);
        Trainer trainer = new Trainer(f[2], f[3], f[4], f[5], Boolean.parseBoolean(f[6]),
                TrainingType.valueOf(f[7]));
        trainer.setUserId(id);
        return new IdAndEntity<>(id, trainer);
    }

    // fields: TRAINING;id;traineeId;trainerId;trainingName;trainingType;trainingDate;trainingDuration
    private IdAndEntity<Training> parseTraining(String[] f) {
        Long id = Long.valueOf(f[1]);
        Training training = new Training(Long.valueOf(f[2]), Long.valueOf(f[3]), f[4],
                TrainingType.valueOf(f[5]), LocalDate.parse(f[6]), Integer.parseInt(f[7]));
        training.setTrainingId(id);
        return new IdAndEntity<>(id, training);
    }

    private record IdAndEntity<T>(Long id, T entity) {
    }
}
