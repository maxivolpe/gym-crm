package com.gymcrm.config;

import com.gymcrm.domain.Trainee;
import com.gymcrm.domain.Trainer;
import com.gymcrm.domain.Training;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Aca vive el "storage" que pide el enunciado: no una base de datos, sino java.util.Map en
 * memoria. La consigna dice dos cosas que a primera vista chocan: (1) que el storage es "comun"
 * (un solo mecanismo, no una DB por entidad) y (2) que "cada Map debe ser un bean de Spring
 * separado", con cada entidad guardada "bajo un namespace separado".
 *
 * <p>La forma de cumplir ambas a la vez es esta: en vez de tener un unico Map gigante con todo
 * mezclado, cada entidad tiene su PROPIO bean Map (ese es su "namespace"), pero los tres cumplen
 * el mismo rol conceptual (reemplazar una base de datos por una estructura en memoria). Cada DAO
 * solo conoce y usa el Map de su propia entidad.</p>
 *
 * <p>Se usa {@link ConcurrentHashMap} en lugar de HashMap: aunque esta app de consola es
 * single-thread, es el tipo de decision "defensiva" que evita un bug real si en el futuro dos
 * requests HTTP concurrentes tocaran el mismo storage.</p>
 */
@Configuration
public class StorageConfig {

    @Bean(name = "traineeStorage")
    public Map<Long, Trainee> traineeStorage() {
        return new ConcurrentHashMap<>();
    }

    @Bean(name = "trainerStorage")
    public Map<Long, Trainer> trainerStorage() {
        return new ConcurrentHashMap<>();
    }

    @Bean(name = "trainingStorage")
    public Map<Long, Training> trainingStorage() {
        return new ConcurrentHashMap<>();
    }
}
