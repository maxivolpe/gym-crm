package com.gymcrm.workload.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import org.springframework.data.domain.Persistable;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Resumen de horas de un trainer (tabla {@code trainer_workloads}): sus datos basicos mas los
 * minutos acumulados por anio y mes. Es la raiz del agregado: los meses solo se tocan a traves de
 * {@link #addMinutes} y {@link #subtractMinutes}, que mantienen las reglas del calculo en un solo
 * lugar (y se prueban sin base de datos).
 *
 * <p>El id es el username del trainer: es el identificador que ya usa el resto de la plataforma.</p>
 *
 * <p>Implementa {@link Persistable} por una razon de concurrencia, no de estilo. El id lo asigna la
 * aplicacion, y en ese caso Spring Data no puede saber si el objeto es nuevo, asi que al guardarlo
 * usa {@code merge}: si otro hilo ya creo esa fila, {@code merge} no falla sino que COPIA este objeto
 * encima de la fila existente y borra los meses que este no tenia (se pierden minutos en silencio).
 * Declarando "soy nuevo" Spring Data usa {@code persist}, que SI falla si la fila existe, y el
 * servicio resuelve ese choque reintentando.</p>
 */
@Entity
@Table(name = "trainer_workloads")
public class TrainerWorkload implements Persistable<String> {

    @Id
    @Column(name = "username", nullable = false, updatable = false)
    private String username;

    @Column(name = "first_name", nullable = false)
    private String firstName;

    @Column(name = "last_name", nullable = false)
    private String lastName;

    @Column(name = "active", nullable = false)
    private boolean active;

    /** {@code orphanRemoval}: al sacar un mes de la lista, Hibernate borra su fila. */
    @OneToMany(mappedBy = "trainer", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<MonthlyWorkload> months = new ArrayList<>();

    /** No es una columna: true hasta que el objeto se guarda o se carga de la base. Ver {@link Persistable}. */
    @Transient
    private boolean newEntity = true;

    /** Requerido por JPA. */
    protected TrainerWorkload() {
    }

    public TrainerWorkload(String username, String firstName, String lastName, boolean active) {
        this.username = requireText(username, "username");
        updateTrainerData(firstName, lastName, active);
    }

    /** Cada aviso trae los datos vigentes del trainer: se guardan los ultimos que llegaron. */
    public void updateTrainerData(String firstName, String lastName, boolean active) {
        this.firstName = requireText(firstName, "firstName");
        this.lastName = requireText(lastName, "lastName");
        this.active = active;
    }

    /** Suma {@code minutes} al mes indicado (lo crea si todavia no tenia horas). */
    public void addMinutes(YearMonth period, int minutes) {
        requirePositive(minutes);
        findMonth(period).ifPresentOrElse(
                month -> month.add(minutes),
                () -> months.add(new MonthlyWorkload(this, period, minutes)));
    }

    /**
     * Resta {@code minutes} al mes indicado sin bajar de cero; si el mes queda en cero se elimina.
     *
     * @return los minutos que no se pudieron restar porque el mes tenia menos (0 si alcanzaban;
     *         si el mes no existia, devuelve {@code minutes}). Permite al llamador avisar del desfase.
     */
    public int subtractMinutes(YearMonth period, int minutes) {
        requirePositive(minutes);
        Optional<MonthlyWorkload> found = findMonth(period);
        if (found.isEmpty()) {
            return minutes;
        }
        MonthlyWorkload month = found.get();
        int shortfall = month.subtract(minutes);
        if (month.getDurationMinutes() == 0) {
            months.remove(month);
        }
        return shortfall;
    }

    /** Minutos del mes indicado; 0 si el trainer no tuvo entrenamientos ese mes. */
    public int minutesOf(YearMonth period) {
        return findMonth(period).map(MonthlyWorkload::getDurationMinutes).orElse(0);
    }

    private Optional<MonthlyWorkload> findMonth(YearMonth period) {
        Objects.requireNonNull(period, "period");
        return months.stream().filter(month -> month.isFor(period)).findFirst();
    }

    private static int requirePositive(int minutes) {
        if (minutes <= 0) {
            throw new IllegalArgumentException("Los minutos deben ser positivos: " + minutes);
        }
        return minutes;
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " es obligatorio");
        }
        return value;
    }

    @Override
    public String getId() {
        return username;
    }

    @Override
    public boolean isNew() {
        return newEntity;
    }

    /** Despues de guardarse o de cargarse de la base, el objeto deja de ser "nuevo". */
    @PostPersist
    @PostLoad
    void markNotNew() {
        this.newEntity = false;
    }

    public String getUsername() {
        return username;
    }

    public String getFirstName() {
        return firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public boolean isActive() {
        return active;
    }

    /** Vista de solo lectura: los meses se modifican unicamente con addMinutes / subtractMinutes. */
    public List<MonthlyWorkload> getMonths() {
        return Collections.unmodifiableList(months);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        return username.equals(((TrainerWorkload) o).username);
    }

    @Override
    public int hashCode() {
        return Objects.hash(username);
    }

    /** Sin la lista de meses: es LAZY y romperia si se loguea fuera de la transaccion. */
    @Override
    public String toString() {
        return "TrainerWorkload{username='" + username + "', active=" + active + '}';
    }
}
