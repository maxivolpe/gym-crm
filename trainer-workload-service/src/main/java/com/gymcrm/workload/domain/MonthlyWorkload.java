package com.gymcrm.workload.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.YearMonth;

/**
 * Total de minutos de entrenamiento de UN trainer en UN mes (tabla {@code monthly_workloads}).
 * Es parte del agregado {@link TrainerWorkload}: solo ese lo crea y lo modifica (por eso los
 * metodos de escritura son privados del paquete). La restriccion unica garantiza una sola fila por
 * trainer, anio y mes.
 */
@Entity
@Table(name = "monthly_workloads",
        uniqueConstraints = @UniqueConstraint(name = "uk_monthly_workload_period",
                columnNames = {"trainer_username", "training_year", "training_month"}))
public class MonthlyWorkload {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "trainer_username", nullable = false, updatable = false)
    private TrainerWorkload trainer;

    @Column(name = "training_year", nullable = false, updatable = false)
    private int year;

    @Column(name = "training_month", nullable = false, updatable = false)
    private int month;

    /** Duracion total del mes, en minutos (misma unidad que guarda gym-crm). */
    @Column(name = "duration_minutes", nullable = false)
    private int durationMinutes;

    /** Requerido por JPA. */
    protected MonthlyWorkload() {
    }

    MonthlyWorkload(TrainerWorkload trainer, YearMonth period, int durationMinutes) {
        this.trainer = trainer;
        this.year = period.getYear();
        this.month = period.getMonthValue();
        this.durationMinutes = durationMinutes;
    }

    boolean isFor(YearMonth period) {
        return year == period.getYear() && month == period.getMonthValue();
    }

    void add(int minutes) {
        durationMinutes += minutes;
    }

    /**
     * Resta hasta {@code minutes}, sin bajar de cero.
     *
     * @return los minutos que NO se pudieron restar porque no alcanzaban (0 si alcanzaban)
     */
    int subtract(int minutes) {
        int removed = Math.min(minutes, durationMinutes);
        durationMinutes -= removed;
        return minutes - removed;
    }

    public int getYear() {
        return year;
    }

    public int getMonth() {
        return month;
    }

    public int getDurationMinutes() {
        return durationMinutes;
    }
}