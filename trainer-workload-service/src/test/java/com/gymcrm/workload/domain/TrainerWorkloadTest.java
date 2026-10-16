package com.gymcrm.workload.domain;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.YearMonth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Reglas del calculo de horas. Sin Spring ni base de datos: corre en milisegundos. */
class TrainerWorkloadTest {

    private static final YearMonth OCTOBER = YearMonth.of(2026, 10);
    private static final YearMonth NOVEMBER = YearMonth.of(2026, 11);

    private TrainerWorkload workload;

    @BeforeEach
    void setUp() {
        workload = new TrainerWorkload("John.Doe", "John", "Doe", true);
    }

    @Test
    @DisplayName("sumar en un mes sin horas lo crea con esos minutos")
    void addMinutes_enUnMesNuevo_loCrea() {
        workload.addMinutes(OCTOBER, 60);

        assertThat(workload.minutesOf(OCTOBER)).isEqualTo(60);
        assertThat(workload.getMonths()).hasSize(1);
    }

    @Test
    @DisplayName("sumar dos veces en el mismo mes acumula en una sola entrada")
    void addMinutes_enElMismoMes_acumula() {
        workload.addMinutes(OCTOBER, 60);
        workload.addMinutes(OCTOBER, 30);

        assertThat(workload.minutesOf(OCTOBER)).isEqualTo(90);
        assertThat(workload.getMonths()).hasSize(1);
    }

    @Test
    @DisplayName("cada mes lleva su propio total")
    void addMinutes_enMesesDistintos_noSeMezclan() {
        workload.addMinutes(OCTOBER, 60);
        workload.addMinutes(NOVEMBER, 45);

        assertThat(workload.minutesOf(OCTOBER)).isEqualTo(60);
        assertThat(workload.minutesOf(NOVEMBER)).isEqualTo(45);
        assertThat(workload.getMonths()).hasSize(2);
    }

    @Test
    @DisplayName("el mismo mes de otro anio es un periodo distinto")
    void addMinutes_distintoAnio_noSeMezcla() {
        workload.addMinutes(OCTOBER, 60);
        workload.addMinutes(YearMonth.of(2027, 10), 20);

        assertThat(workload.minutesOf(OCTOBER)).isEqualTo(60);
        assertThat(workload.minutesOf(YearMonth.of(2027, 10))).isEqualTo(20);
    }

    @Test
    @DisplayName("restar descuenta del total del mes y no devuelve faltante")
    void subtractMinutes_descuentaDelTotal() {
        workload.addMinutes(OCTOBER, 90);

        int shortfall = workload.subtractMinutes(OCTOBER, 30);

        assertThat(shortfall).isZero();
        assertThat(workload.minutesOf(OCTOBER)).isEqualTo(60);
    }

    @Test
    @DisplayName("si el mes queda en cero se elimina de la lista")
    void subtractMinutes_hastaCero_eliminaElMes() {
        workload.addMinutes(OCTOBER, 60);

        int shortfall = workload.subtractMinutes(OCTOBER, 60);

        assertThat(shortfall).isZero();
        assertThat(workload.getMonths()).isEmpty();
        assertThat(workload.minutesOf(OCTOBER)).isZero();
    }

    @Test
    @DisplayName("restar mas de lo acumulado no baja de cero y devuelve el faltante")
    void subtractMinutes_masDeLoAcumulado_devuelveElFaltante() {
        workload.addMinutes(OCTOBER, 40);

        int shortfall = workload.subtractMinutes(OCTOBER, 100);

        assertThat(shortfall).isEqualTo(60);
        assertThat(workload.getMonths()).isEmpty();
    }

    @Test
    @DisplayName("restar en un mes sin horas no cambia nada y devuelve todo lo pedido")
    void subtractMinutes_mesInexistente_noHaceNada() {
        int shortfall = workload.subtractMinutes(OCTOBER, 30);

        assertThat(shortfall).isEqualTo(30);
        assertThat(workload.getMonths()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, -60})
    @DisplayName("los minutos tienen que ser positivos, para sumar y para restar")
    void minutosNoPositivos_sonRechazados(int minutes) {
        assertThatThrownBy(() -> workload.addMinutes(OCTOBER, minutes))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> workload.subtractMinutes(OCTOBER, minutes))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("updateTrainerData se queda con los ultimos datos recibidos")
    void updateTrainerData_guardaLosUltimosDatos() {
        workload.updateTrainerData("Johnny", "Doe-Smith", false);

        assertThat(workload.getFirstName()).isEqualTo("Johnny");
        assertThat(workload.getLastName()).isEqualTo("Doe-Smith");
        assertThat(workload.isActive()).isFalse();
        assertThat(workload.getUsername()).isEqualTo("John.Doe");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    @DisplayName("username, nombre y apellido son obligatorios")
    void constructor_conTextoFaltante_loRechaza(String blank) {
        assertThatThrownBy(() -> new TrainerWorkload(blank, "John", "Doe", true))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("username");
        assertThatThrownBy(() -> new TrainerWorkload("John.Doe", blank, "Doe", true))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("firstName");
        assertThatThrownBy(() -> new TrainerWorkload("John.Doe", "John", blank, true))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("lastName");
    }

    @Test
    @DisplayName("la lista de meses es de solo lectura")
    void getMonths_noSePuedeModificarDesdeAfuera() {
        workload.addMinutes(OCTOBER, 60);

        assertThatThrownBy(() -> workload.getMonths().clear())
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    @DisplayName("dos resumenes son el mismo si tienen el mismo username")
    void equals_comparaPorUsername() {
        TrainerWorkload same = new TrainerWorkload("John.Doe", "Otro", "Nombre", false);
        TrainerWorkload other = new TrainerWorkload("Jane.Roe", "Jane", "Roe", true);

        assertThat(workload).isEqualTo(same).hasSameHashCodeAs(same).isNotEqualTo(other);
        assertThat(workload.toString()).contains("John.Doe").doesNotContain("months");
    }
}