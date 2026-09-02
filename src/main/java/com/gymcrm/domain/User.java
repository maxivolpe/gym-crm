package com.gymcrm.domain;

import java.util.Objects;

/**
 * Campos comunes a cualquier persona que usa el sistema (Trainee o Trainer).
 * En el diagrama del enunciado, User es la superclase de la que heredan Trainer y Trainee
 * (flecha con triangulo hueco = herencia). No es una entidad que se persista por si sola:
 * no tiene su propio storage ni DAO, solo existe para no repetir estos 5 campos en las dos
 * subclases (principio DRY).
 */
public abstract class User {

    private Long userId;
    private String firstName;
    private String lastName;
    private String username;
    private String password;
    private boolean active;

    protected User() {
    }

    protected User(String firstName, String lastName, String username, String password, boolean active) {
        this.firstName = firstName;
        this.lastName = lastName;
        this.username = username;
        this.password = password;
        this.active = active;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public String getFirstName() {
        return firstName;
    }

    public void setFirstName(String firstName) {
        this.firstName = firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public void setLastName(String lastName) {
        this.lastName = lastName;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        // getClass() (no instanceof) para que un Trainee nunca sea "igual" a un Trainer aunque
        // compartan el mismo userId por casualidad: son namespaces de id distintos.
        if (o == null || getClass() != o.getClass()) return false;
        User user = (User) o;
        // Una entidad sin id asignado todavia (recien instanciada, aun no persistida) solo es igual
        // a si misma: dos "new Trainee()" distintos NO son el mismo trainee aunque ambos tengan
        // userId == null. Sin este guard, Objects.equals(null, null) los daria por iguales y se
        // pisarian dentro de un HashSet / como clave de un Map.
        if (userId == null || user.userId == null) return false;
        return userId.equals(user.userId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(getClass(), userId);
    }

    /**
     * OJO: a proposito NO se incluye el password aca. toString() es lo primero que termina en un
     * log (log.info("Trainee creado: {}", trainee)), y el criterio de logging del enunciado exige
     * no exponer datos sensibles.
     */
    @Override
    public String toString() {
        return "userId=" + userId +
                ", firstName='" + firstName + '\'' +
                ", lastName='" + lastName + '\'' +
                ", username='" + username + '\'' +
                ", password='****'" +
                ", active=" + active;
    }
}
