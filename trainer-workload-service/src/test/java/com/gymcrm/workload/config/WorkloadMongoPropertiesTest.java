package com.gymcrm.workload.config;

import com.mongodb.MongoClientSettings;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Configuracion de la conexion con Mongo: el valor por defecto, las validaciones y que de verdad llegue al driver. */
class WorkloadMongoPropertiesTest {

    private static WorkloadMongoProperties bind(Map<String, String> properties) {
        return new Binder(new MapConfigurationPropertySource(properties))
                .bindOrCreate("gymcrm.workload.mongo", WorkloadMongoProperties.class);
    }

    @Test
    @DisplayName("sin configurar, el driver espera 5 s a un servidor (y no los 30 s de fabrica)")
    void porDefecto_cincoSegundos() {
        assertThat(bind(Map.of()).serverSelectionTimeout()).isEqualTo(Duration.ofSeconds(5));
    }

    @Test
    @DisplayName("se puede configurar con la sintaxis de duraciones de Spring")
    void seConfiguraPorPropiedad() {
        assertThat(bind(Map.of("gymcrm.workload.mongo.server-selection-timeout", "700ms")).serverSelectionTimeout())
                .isEqualTo(Duration.ofMillis(700));
    }

    @Test
    @DisplayName("un timeout en cero o negativo es una configuracion invalida: el servicio no arranca")
    void timeoutInvalido_falla() {
        assertThatThrownBy(() -> new WorkloadMongoProperties(Duration.ZERO))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("server-selection-timeout");
        assertThatThrownBy(() -> new WorkloadMongoProperties(Duration.ofSeconds(-1)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new WorkloadMongoProperties(null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("el timeout configurado llega a los ajustes del cliente de Mongo, por encima de lo que diga la URI")
    void elCustomizerAplicaElTimeoutAlDriver() {
        MongoClientSettings.Builder builder = MongoClientSettings.builder()
                .applyConnectionString(new com.mongodb.ConnectionString(
                        "mongodb://localhost:27017/db?serverSelectionTimeoutMS=99999"));

        MongoConfig.workloadMongoClientCustomizer(new WorkloadMongoProperties(Duration.ofMillis(1500)))
                .customize(builder);

        assertThat(builder.build().getClusterSettings().getServerSelectionTimeout(TimeUnit.MILLISECONDS))
                .isEqualTo(1500);
    }
}
