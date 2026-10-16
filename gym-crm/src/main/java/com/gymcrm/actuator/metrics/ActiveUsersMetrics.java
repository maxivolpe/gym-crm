package com.gymcrm.actuator.metrics;

import com.gymcrm.dao.TraineeDao;
import com.gymcrm.dao.TrainerDao;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Metrica propia de ESTADO (punto 2.b): {@value MetricNames#ACTIVE_USERS}, un gauge por rol.
 *
 * <p>Los contadores ({@code @Counted}/{@code @Timed}) cuentan eventos; un gauge en cambio muestra
 * un valor actual que sube y baja (activar/desactivar, borrar un trainee). Por eso no se lleva la
 * cuenta en memoria: la funcion del gauge consulta la base en cada lectura (cada scrape de
 * Prometheus), asi el valor es correcto aunque la app se reinicie o haya otra instancia.</p>
 *
 * <p>Spring Boot enlaza automaticamente todo bean {@link MeterBinder} al registro de metricas.</p>
 */
@Component
public class ActiveUsersMetrics implements MeterBinder {

    private static final Logger log = LoggerFactory.getLogger(ActiveUsersMetrics.class);

    private final TraineeDao traineeDao;
    private final TrainerDao trainerDao;

    public ActiveUsersMetrics(TraineeDao traineeDao, TrainerDao trainerDao) {
        this.traineeDao = traineeDao;
        this.trainerDao = trainerDao;
    }

    @Override
    public void bindTo(MeterRegistry registry) {
        Gauge.builder(MetricNames.ACTIVE_USERS, traineeDao, TraineeDao::countActive)
                .description(MetricNames.ACTIVE_USERS_DESCRIPTION)
                .tag(MetricNames.TAG_ROLE, MetricNames.TRAINEE)
                .register(registry);
        Gauge.builder(MetricNames.ACTIVE_USERS, trainerDao, TrainerDao::countActive)
                .description(MetricNames.ACTIVE_USERS_DESCRIPTION)
                .tag(MetricNames.TAG_ROLE, MetricNames.TRAINER)
                .register(registry);
        log.info("Metrica {} registrada para los roles {} y {}",
                MetricNames.ACTIVE_USERS, MetricNames.TRAINEE, MetricNames.TRAINER);
    }
}
