package com.gymcrm.workload.domain;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Resumen de entrenamientos de un trainer (coleccion {@code trainer_training_summaries} de MongoDB): sus datos basicos
 * mas la lista de anios, cada uno con su lista de meses y los minutos acumulados de cada mes. Es el documento que pide
 * Task_NoSQL:
 *
 * <pre>
 * {
 *   _id: "John.Doe",                       // Trainer Username
 *   firstName: "John", lastName: "Doe",    // Trainer First / Last Name
 *   status: true,                          // Trainer Status (boolean)
 *   years: [ { year: 2026, months: [ { month: 10, trainingSummaryDuration: 120 } ] } ],
 *   processedMessageIds: [ "ID:...", ... ], // tecnico: ver abajo
 *   version: 3                             // tecnico: control de concurrencia optimista
 * }
 * </pre>
 *
 * <p>Es la raiz del agregado: anios y meses solo se tocan a traves de {@link #addMinutes} y {@link #subtractMinutes},
 * que mantienen las reglas del calculo en un solo lugar (y se prueban sin base de datos). El id es el username del
 * trainer, el identificador que ya usa toda la plataforma: la busqueda y la actualizacion "por Username" son las
 * consultas por {@code _id}, las mas baratas de Mongo.</p>
 *
 * <p>Los dos campos tecnicos existen porque MongoDB standalone no tiene transacciones entre documentos, pero SI hace
 * atomica la escritura de un solo documento:</p>
 * <ul>
 *   <li>{@code version}: si dos escritores cargan el mismo documento y ambos lo guardan, el segundo falla (en vez de
 *       pisar el cambio del primero) y el servicio reintenta con el documento ya actualizado.</li>
 *   <li>{@code processedMessageIds}: los ultimos mensajes de ActiveMQ ya aplicados a este trainer. ActiveMQ entrega
 *       <b>al menos una vez</b>, asi que un aviso reentregado no debe sumar dos veces; guardar la marca dentro del mismo
 *       documento hace que "horas y marca" se confirmen juntas en una sola escritura atomica.</li>
 * </ul>
 */
@Document(collection = TrainerTrainingSummary.COLLECTION)
@CompoundIndex(name = TrainerTrainingSummary.NAME_INDEX, def = "{'firstName': 1, 'lastName': 1}")
public class TrainerTrainingSummary {

    public static final String COLLECTION = "trainer_training_summaries";

    /** Indice que acelera la busqueda por nombre y apellido (Note 1 del enunciado). */
    public static final String NAME_INDEX = "idx_trainer_first_last_name";

    /**
     * Cuantas marcas de mensaje se recuerdan por trainer. Alcanza de sobra: los avisos de un trainer se procesan de a
     * uno y en orden, asi que una reentrega solo puede ser de los ultimos mensajes (el que quedo sin confirmar al
     * broker y los que ya venian por delante). Mantiene el documento chico.
     */
    public static final int MAX_REMEMBERED_MESSAGES = 50;

    @Id
    @NotBlank @Size(max = 255)
    private String username;

    @NotBlank @Size(max = 255)
    private String firstName;

    @NotBlank @Size(max = 255)
    private String lastName;

    /** Se guarda como {@code status} (Trainer Status, boolean), el nombre del enunciado. */
    @Field("status")
    private boolean active;

    @Valid
    private List<YearSummary> years = new ArrayList<>();

    private List<String> processedMessageIds = new ArrayList<>();

    @Version
    private Long version;

    /** Requerido por Spring Data para reconstruir el documento al leerlo de Mongo. */
    protected TrainerTrainingSummary() {
    }

    public TrainerTrainingSummary(String username, String firstName, String lastName, boolean active) {
        this.username = requireText(username, "username");
        updateTrainerData(firstName, lastName, active);
    }

    /** Cada aviso trae los datos vigentes del trainer: se guardan los ultimos que llegaron. */
    public void updateTrainerData(String firstName, String lastName, boolean active) {
        this.firstName = requireText(firstName, "firstName");
        this.lastName = requireText(lastName, "lastName");
        this.active = active;
    }

    /** Suma {@code minutes} al mes indicado (crea el anio y el mes si todavia no tenian horas). */
    public void addMinutes(YearMonth period, int minutes) {
        requirePositive(minutes);
        Objects.requireNonNull(period, "period");
        Optional<MonthSummary> found = findMonth(period);
        if (found.isPresent()) {
            found.get().add(minutes);
            return;
        }
        findYear(period.getYear()).orElseGet(() -> addYear(period.getYear()))
                .addMonth(period.getMonthValue(), minutes);
    }

    /**
     * Resta {@code minutes} al mes indicado sin bajar de cero; si el mes queda en cero se elimina (y el anio, si se
     * queda sin meses).
     *
     * @return los minutos que no se pudieron restar porque el mes tenia menos (0 si alcanzaban; si el mes no existia,
     *         devuelve {@code minutes}). Permite al llamador avisar del desfase.
     */
    public int subtractMinutes(YearMonth period, int minutes) {
        requirePositive(minutes);
        Objects.requireNonNull(period, "period");
        Optional<YearSummary> year = findYear(period.getYear());
        Optional<MonthSummary> found = year.flatMap(entry -> entry.findMonth(period.getMonthValue()));
        if (found.isEmpty()) {
            return minutes;
        }
        MonthSummary month = found.get();
        int shortfall = month.subtract(minutes);
        if (month.getTrainingSummaryDuration() == 0) {
            year.get().removeMonth(month);
            if (year.get().isEmpty()) {
                years.remove(year.get());
            }
        }
        return shortfall;
    }

    /** Minutos del mes indicado; 0 si el trainer no tuvo entrenamientos ese mes. */
    public int minutesOf(YearMonth period) {
        Objects.requireNonNull(period, "period");
        return findMonth(period).map(MonthSummary::getTrainingSummaryDuration).orElse(0);
    }

    /** {@code true} si el aviso con ese id ya se aplico a este trainer (entrega repetida del broker). */
    public boolean hasProcessed(String messageId) {
        return processedMessageIds.contains(messageId);
    }

    /** Recuerda el mensaje como aplicado; si ya hay {@link #MAX_REMEMBERED_MESSAGES}, olvida el mas viejo. */
    public void markProcessed(String messageId) {
        requireText(messageId, "messageId");
        processedMessageIds.add(messageId);
        if (processedMessageIds.size() > MAX_REMEMBERED_MESSAGES) {
            processedMessageIds.remove(0);
        }
    }

    private Optional<YearSummary> findYear(int year) {
        return years.stream().filter(entry -> entry.getYear() == year).findFirst();
    }

    private Optional<MonthSummary> findMonth(YearMonth period) {
        return findYear(period.getYear()).flatMap(entry -> entry.findMonth(period.getMonthValue()));
    }

    private YearSummary addYear(int year) {
        YearSummary created = new YearSummary(year);
        years.add(created);
        years.sort(Comparator.comparingInt(YearSummary::getYear));
        return created;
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

    /** Vista de solo lectura: anios y meses se modifican unicamente con addMinutes / subtractMinutes. */
    public List<YearSummary> getYears() {
        return Collections.unmodifiableList(years);
    }

    /** Version del documento (null hasta que se inserta): la usa Spring Data para el control optimista. */
    public Long getVersion() {
        return version;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        return username.equals(((TrainerTrainingSummary) o).username);
    }

    @Override
    public int hashCode() {
        return Objects.hash(username);
    }

    @Override
    public String toString() {
        return "TrainerTrainingSummary{username='" + username + "', active=" + active + '}';
    }
}
