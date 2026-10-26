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

/** Reglas del calculo del documento de Mongo. Sin Spring ni base de datos: corre en milisegundos. */
class TrainerTrainingSummaryTest {

    private static final YearMonth OCTOBER = YearMonth.of(2026, 10);
    private static final YearMonth NOVEMBER = YearMonth.of(2026, 11);
    private static final YearMonth OCTOBER_NEXT_YEAR = YearMonth.of(2027, 10);

    private TrainerTrainingSummary summary;

    @BeforeEach
    void setUp() {
        summary = new TrainerTrainingSummary("John.Doe", "John", "Doe", true);
    }

    @Test
    @DisplayName("un trainer nuevo guarda sus datos y no tiene anios")
    void constructor_guardaLosDatosYEmpiezaSinHoras() {
        assertThat(summary.getUsername()).isEqualTo("John.Doe");
        assertThat(summary.getFirstName()).isEqualTo("John");
        assertThat(summary.getLastName()).isEqualTo("Doe");
        assertThat(summary.isActive()).isTrue();
        assertThat(summary.getYears()).isEmpty();
        assertThat(summary.getVersion()).isNull();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"  "})
    @DisplayName("username, nombre y apellido son obligatorios")
    void constructor_sinTextoObligatorio_falla(String blank) {
        assertThatThrownBy(() -> new TrainerTrainingSummary(blank, "John", "Doe", true))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("username");
        assertThatThrownBy(() -> new TrainerTrainingSummary("John.Doe", blank, "Doe", true))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("firstName");
        assertThatThrownBy(() -> new TrainerTrainingSummary("John.Doe", "John", blank, true))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("lastName");
    }

    @Test
    @DisplayName("los datos del trainer se actualizan con los ultimos que llegaron")
    void updateTrainerData_reemplazaNombreApellidoYEstado() {
        summary.updateTrainerData("Johnny", "Doe-Smith", false);

        assertThat(summary.getFirstName()).isEqualTo("Johnny");
        assertThat(summary.getLastName()).isEqualTo("Doe-Smith");
        assertThat(summary.isActive()).isFalse();
    }

    @Test
    @DisplayName("sumar en un mes sin horas crea el anio y el mes con esos minutos")
    void addMinutes_enUnMesNuevo_creaAnioYMes() {
        summary.addMinutes(OCTOBER, 60);

        assertThat(summary.minutesOf(OCTOBER)).isEqualTo(60);
        assertThat(summary.getYears()).hasSize(1);
        assertThat(summary.getYears().get(0).getYear()).isEqualTo(2026);
        assertThat(summary.getYears().get(0).getMonths()).hasSize(1);
        assertThat(summary.getYears().get(0).getMonths().get(0).getMonth()).isEqualTo(10);
    }

    @Test
    @DisplayName("sumar dos veces en el mismo mes acumula en una sola entrada (formula del enunciado)")
    void addMinutes_enElMismoMes_acumula() {
        summary.addMinutes(OCTOBER, 60);
        summary.addMinutes(OCTOBER, 30);

        assertThat(summary.minutesOf(OCTOBER)).isEqualTo(90);
        assertThat(summary.getYears()).hasSize(1);
        assertThat(summary.getYears().get(0).getMonths()).hasSize(1);
    }

    @Test
    @DisplayName("cada mes del mismo anio lleva su propio total")
    void addMinutes_enMesesDistintos_noSeMezclan() {
        summary.addMinutes(NOVEMBER, 45);
        summary.addMinutes(OCTOBER, 60);

        assertThat(summary.minutesOf(OCTOBER)).isEqualTo(60);
        assertThat(summary.minutesOf(NOVEMBER)).isEqualTo(45);
        assertThat(summary.getYears()).hasSize(1);
        assertThat(summary.getYears().get(0).getMonths()).extracting(MonthSummary::getMonth).containsExactly(10, 11);
    }

    @Test
    @DisplayName("el mismo mes de otro anio es un periodo distinto, y los anios quedan ordenados")
    void addMinutes_distintoAnio_agregaOtroAnioOrdenado() {
        summary.addMinutes(OCTOBER_NEXT_YEAR, 20);
        summary.addMinutes(OCTOBER, 60);

        assertThat(summary.minutesOf(OCTOBER)).isEqualTo(60);
        assertThat(summary.minutesOf(OCTOBER_NEXT_YEAR)).isEqualTo(20);
        assertThat(summary.getYears()).extracting(YearSummary::getYear).containsExactly(2026, 2027);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, -60})
    @DisplayName("solo se pueden sumar minutos positivos")
    void addMinutes_noPositivo_falla(int minutes) {
        assertThatThrownBy(() -> summary.addMinutes(OCTOBER, minutes))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(summary.getYears()).isEmpty();
    }

    @Test
    @DisplayName("el periodo es obligatorio")
    void periodoNulo_falla() {
        assertThatThrownBy(() -> summary.addMinutes(null, 10)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> summary.subtractMinutes(null, 10)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> summary.minutesOf(null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    @DisplayName("un total que desbordaria el numero falla en vez de quedar negativo")
    void addMinutes_desborde_falla() {
        summary.addMinutes(OCTOBER, Integer.MAX_VALUE);

        assertThatThrownBy(() -> summary.addMinutes(OCTOBER, 1)).isInstanceOf(ArithmeticException.class);
        assertThat(summary.minutesOf(OCTOBER)).isEqualTo(Integer.MAX_VALUE);
    }

    @Test
    @DisplayName("restar descuenta del total del mes y no devuelve faltante")
    void subtractMinutes_descuentaDelTotal() {
        summary.addMinutes(OCTOBER, 100);

        int shortfall = summary.subtractMinutes(OCTOBER, 40);

        assertThat(shortfall).isZero();
        assertThat(summary.minutesOf(OCTOBER)).isEqualTo(60);
    }

    @Test
    @DisplayName("restar de mas deja el mes en cero, lo elimina y devuelve lo que faltaba")
    void subtractMinutes_demasiado_quitaElMesYDevuelveElFaltante() {
        summary.addMinutes(OCTOBER, 30);
        summary.addMinutes(NOVEMBER, 10);

        int shortfall = summary.subtractMinutes(OCTOBER, 50);

        assertThat(shortfall).isEqualTo(20);
        assertThat(summary.minutesOf(OCTOBER)).isZero();
        assertThat(summary.getYears().get(0).getMonths()).extracting(MonthSummary::getMonth).containsExactly(11);
    }

    @Test
    @DisplayName("si el anio se queda sin meses, tambien se elimina")
    void subtractMinutes_ultimoMesDelAnio_quitaElAnio() {
        summary.addMinutes(OCTOBER, 30);
        summary.addMinutes(OCTOBER_NEXT_YEAR, 30);

        summary.subtractMinutes(OCTOBER, 30);

        assertThat(summary.getYears()).extracting(YearSummary::getYear).containsExactly(2027);
    }

    @Test
    @DisplayName("restar de un mes (o un anio) sin horas no cambia nada y devuelve todo como faltante")
    void subtractMinutes_enUnPeriodoSinHoras_devuelveTodo() {
        summary.addMinutes(OCTOBER, 30);

        assertThat(summary.subtractMinutes(NOVEMBER, 15)).isEqualTo(15);
        assertThat(summary.subtractMinutes(OCTOBER_NEXT_YEAR, 15)).isEqualTo(15);
        assertThat(summary.minutesOf(OCTOBER)).isEqualTo(30);
    }

    @Test
    @DisplayName("solo se pueden restar minutos positivos")
    void subtractMinutes_noPositivo_falla() {
        assertThatThrownBy(() -> summary.subtractMinutes(OCTOBER, 0)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("un mes sin entrenamientos vale cero minutos")
    void minutesOf_mesSinHoras_esCero() {
        assertThat(summary.minutesOf(OCTOBER)).isZero();
    }

    @Test
    @DisplayName("recuerda los mensajes aplicados y reconoce una entrega repetida")
    void markProcessed_recuerdaElMensaje() {
        assertThat(summary.hasProcessed("ID:1")).isFalse();

        summary.markProcessed("ID:1");

        assertThat(summary.hasProcessed("ID:1")).isTrue();
        assertThat(summary.hasProcessed("ID:2")).isFalse();
    }

    @Test
    @DisplayName("solo recuerda los ultimos mensajes: al pasarse del tope olvida el mas viejo")
    void markProcessed_conMuchosMensajes_olvidaElMasViejo() {
        for (int i = 0; i <= TrainerTrainingSummary.MAX_REMEMBERED_MESSAGES; i++) {
            summary.markProcessed("ID:" + i);
        }

        assertThat(summary.hasProcessed("ID:0")).isFalse();
        assertThat(summary.hasProcessed("ID:1")).isTrue();
        assertThat(summary.hasProcessed("ID:" + TrainerTrainingSummary.MAX_REMEMBERED_MESSAGES)).isTrue();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @DisplayName("el id de mensaje es obligatorio")
    void markProcessed_sinId_falla(String blank) {
        assertThatThrownBy(() -> summary.markProcessed(blank)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("la identidad es el username")
    void equalsYHashCode_usanElUsername() {
        TrainerTrainingSummary same = new TrainerTrainingSummary("John.Doe", "Otro", "Nombre", false);
        TrainerTrainingSummary other = new TrainerTrainingSummary("Jane.Roe", "John", "Doe", true);

        assertThat(summary).isEqualTo(same).hasSameHashCodeAs(same).isNotEqualTo(other).isNotEqualTo(null)
                .isNotEqualTo("John.Doe");
        assertThat(summary.toString()).contains("John.Doe");
    }
}
