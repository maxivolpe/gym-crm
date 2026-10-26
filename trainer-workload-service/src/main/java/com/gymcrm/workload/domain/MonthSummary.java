package com.gymcrm.workload.domain;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/**
 * Total de minutos de entrenamiento de UN trainer en UN mes: el elemento de la lista {@code months} de un
 * {@link YearSummary}. Vive embebido dentro del documento del trainer (no es una coleccion aparte), y solo
 * {@link TrainerTrainingSummary} lo modifica.
 */
public class MonthSummary {

    @Min(1) @Max(12)
    private int month;

    /** Duracion total del mes, en minutos (misma unidad que guarda gym-crm). Es un numero, como pide el enunciado. */
    @Min(0)
    private int trainingSummaryDuration;

    /** Requerido por Spring Data para reconstruir el objeto al leerlo de Mongo. */
    protected MonthSummary() {
    }

    MonthSummary(int month, int trainingSummaryDuration) {
        this.month = month;
        this.trainingSummaryDuration = trainingSummaryDuration;
    }

    void add(int minutes) {
        // addExact: un desborde de int fallaria en voz alta en vez de guardar un total negativo en silencio.
        trainingSummaryDuration = Math.addExact(trainingSummaryDuration, minutes);
    }

    /**
     * Resta hasta {@code minutes}, sin bajar de cero.
     *
     * @return los minutos que NO se pudieron restar porque no alcanzaban (0 si alcanzaban)
     */
    int subtract(int minutes) {
        int removed = Math.min(minutes, trainingSummaryDuration);
        trainingSummaryDuration -= removed;
        return minutes - removed;
    }

    public int getMonth() {
        return month;
    }

    public int getTrainingSummaryDuration() {
        return trainingSummaryDuration;
    }
}
