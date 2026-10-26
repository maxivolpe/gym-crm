package com.gymcrm.workload.domain;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Un anio de entrenamientos de un trainer con la lista de sus meses: el elemento de la lista {@code years} de un
 * {@link TrainerTrainingSummary}. Embebido en el documento del trainer; solo ese agregado lo modifica.
 */
public class YearSummary {

    @Positive
    private int year;

    @Valid
    private List<MonthSummary> months = new ArrayList<>();

    /** Requerido por Spring Data para reconstruir el objeto al leerlo de Mongo. */
    protected YearSummary() {
    }

    YearSummary(int year) {
        this.year = year;
    }

    Optional<MonthSummary> findMonth(int month) {
        return months.stream().filter(entry -> entry.getMonth() == month).findFirst();
    }

    /** Agrega un mes manteniendo la lista ordenada: el documento queda legible tal cual esta en la base. */
    MonthSummary addMonth(int month, int minutes) {
        MonthSummary created = new MonthSummary(month, minutes);
        months.add(created);
        months.sort(Comparator.comparingInt(MonthSummary::getMonth));
        return created;
    }

    void removeMonth(MonthSummary month) {
        months.remove(month);
    }

    boolean isEmpty() {
        return months.isEmpty();
    }

    public int getYear() {
        return year;
    }

    /** Vista de solo lectura: los meses se modifican unicamente a traves del agregado. */
    public List<MonthSummary> getMonths() {
        return Collections.unmodifiableList(months);
    }
}
