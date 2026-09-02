package com.gymcrm.domain;

import java.time.LocalDate;

/**
 * Perfil de un alumno del gimnasio. Hereda identidad y credenciales de {@link User}
 * y suma los dos campos propios que pide el diagrama: fecha de nacimiento y direccion.
 */
public class Trainee extends User {

    private LocalDate dateOfBirth;
    private String address;

    public Trainee() {
        super();
    }

    public Trainee(String firstName, String lastName, String username, String password,
                    boolean active, LocalDate dateOfBirth, String address) {
        super(firstName, lastName, username, password, active);
        this.dateOfBirth = dateOfBirth;
        this.address = address;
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

    @Override
    public String toString() {
        return "Trainee{" + super.toString() +
                ", dateOfBirth=" + dateOfBirth +
                ", address='" + address + '\'' +
                '}';
    }
}
