package com.gymcrm.domain;

/**
 * Perfil de un entrenador. Hereda identidad y credenciales de {@link User} y suma
 * su especialidad (que disciplina dicta).
 */
public class Trainer extends User {

    private TrainingType specialization;

    public Trainer() {
        super();
    }

    public Trainer(String firstName, String lastName, String username, String password,
                    boolean active, TrainingType specialization) {
        super(firstName, lastName, username, password, active);
        this.specialization = specialization;
    }

    public TrainingType getSpecialization() {
        return specialization;
    }

    public void setSpecialization(TrainingType specialization) {
        this.specialization = specialization;
    }

    @Override
    public String toString() {
        return "Trainer{" + super.toString() +
                ", specialization=" + specialization +
                '}';
    }
}
