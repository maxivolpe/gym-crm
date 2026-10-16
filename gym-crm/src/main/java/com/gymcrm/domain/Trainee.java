package com.gymcrm.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

/**
 * Perfil de un alumno del gimnasio (tabla {@code trainees}). Tiene PK propia (Nota 13) y apunta
 * por FK a su fila en {@code users}.
 */
@Entity
@Table(name = "trainees")
public class Trainee {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "date_of_birth")
    private LocalDate dateOfBirth;

    private String address;

    /**
     * Lado uno-a-uno hacia {@link User} (Nota 4). {@code cascade = ALL} + {@code orphanRemoval}:
     * el trainee "es dueño" de su User, asi que crear/borrar el perfil arrastra su fila en
     * {@code users}. El {@code @OneToOne} es EAGER por defecto, lo que permite leer
     * {@code getUser().getUsername()} despues de cerrada la transaccion.
     */
    @OneToOne(cascade = CascadeType.ALL, orphanRemoval = true, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private User user;

    /**
     * Muchos-a-muchos con Trainer (Nota 5). Trainee es el lado DUEÑO (define la join table
     * {@code trainees_trainers}): los requerimientos 17 y 18 son "los trainers de un trainee",
     * asi que la coleccion vive naturalmente de este lado. LAZY: no se carga salvo que se pida.
     */
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "trainees_trainers",
            joinColumns = @JoinColumn(name = "trainee_id"),
            inverseJoinColumns = @JoinColumn(name = "trainer_id"))
    private Set<Trainer> trainers = new HashSet<>();

    /**
     * Trainings del trainee. {@code cascade = REMOVE}: al hacer hard delete del perfil se borran
     * en cascada sus trainings (Nota 7). Lado inverso: el dueño de la FK es {@link Training}.
     */
    @OneToMany(mappedBy = "trainee", cascade = CascadeType.REMOVE)
    private Set<Training> trainings = new HashSet<>();

    /** Requerido por JPA. */
    public Trainee() {
    }

    public Trainee(User user, LocalDate dateOfBirth, String address) {
        this.user = user;
        this.dateOfBirth = dateOfBirth;
        this.address = address;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public LocalDate getDateOfBirth() {
        return dateOfBirth;
    }

    public void setDateOfBirth(LocalDate dateOfBirth) {
        this.dateOfBirth = dateOfBirth;
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public User getUser() {
        return user;
    }

    public void setUser(User user) {
        this.user = user;
    }

    public Set<Trainer> getTrainers() {
        return trainers;
    }

    public void setTrainers(Set<Trainer> trainers) {
        this.trainers = trainers;
    }

    public Set<Training> getTrainings() {
        return trainings;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        Trainee trainee = (Trainee) o;
        if (id == null || trainee.id == null) return false;
        return id.equals(trainee.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(getClass(), id);
    }

    /** No incluye las colecciones (trainers/trainings): son LAZY y romperian si se loguean fuera de tx. */
    @Override
    public String toString() {
        return "Trainee{id=" + id +
                ", user=" + user +
                ", dateOfBirth=" + dateOfBirth +
                ", address='" + address + '\'' +
                '}';
    }
}
