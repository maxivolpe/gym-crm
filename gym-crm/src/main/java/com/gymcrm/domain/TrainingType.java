package com.gymcrm.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.Objects;

/**
 * Catalogo de disciplinas del gimnasio. En el modulo anterior era un {@code enum}; el enunciado
 * de Hibernate (Notas 12 y 14) pide que sea una TABLA aparte ({@code training_types}) con una
 * lista de valores constante y NO modificable desde la aplicacion, referida por
 * {@link Trainer#getSpecialization()} y {@link Training#getTrainingType()} mediante FK
 * (relacion uno-a-muchos).
 *
 * <p>Por eso ahora es una {@code @Entity} de solo lectura: la aplicacion la consulta
 * (via {@code TrainingTypeDao}) pero nunca la crea ni la actualiza. El contenido se siembra una
 * unica vez en {@code src/main/resources/import.sql}.</p>
 *
 * <p>Motivo de tenerla separada (Nota 14): un mismo tipo ("YOGA") lo comparten miles de trainings
 * y varios trainers. Guardarlo como texto repetido en cada fila seria redundante y fragil (un
 * typo crearia un "tipo" nuevo). Una tabla-catalogo con FK centraliza los valores validos, ahorra
 * espacio y permite renombrar un tipo en un unico lugar.</p>
 */
@Entity
@Table(name = "training_types")
public class TrainingType {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "training_type_name", nullable = false, unique = true)
    private String name;

    /** Requerido por JPA. */
    protected TrainingType() {
    }

    public TrainingType(String name) {
        this.name = name;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        TrainingType that = (TrainingType) o;
        // Sin id asignado todavia -> solo igual a si mismo (mismo criterio que el resto del dominio).
        if (id == null || that.id == null) return false;
        return id.equals(that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }

    @Override
    public String toString() {
        return "TrainingType{id=" + id + ", name='" + name + "'}";
    }
}
