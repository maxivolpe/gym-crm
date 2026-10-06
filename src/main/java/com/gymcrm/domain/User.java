package com.gymcrm.domain;

import com.gymcrm.exception.ConflictException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.Objects;

/**
 * Identidad y credenciales comunes a un Trainee o un Trainer (tabla {@code users}).
 *
 * <p>En el modulo anterior {@code User} era una superclase ABSTRACTA de la que Trainee y Trainer
 * HEREDABAN. Ahora, segun la Nota 4 del enunciado ("Users tiene relacion padre-hijo uno-a-uno con
 * Trainer y Trainee"), pasa a ser una entidad propia a la que Trainee y Trainer APUNTAN por
 * {@code @OneToOne} (composicion en lugar de herencia). Desde un Trainee se accede a estos campos
 * como {@code trainee.getUser().getUsername()}.</p>
 */
@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "first_name", nullable = false)
    private String firstName;

    @Column(name = "last_name", nullable = false)
    private String lastName;

    @Column(nullable = false, unique = true)
    private String username;

    /**
     * Hash BCrypt del password ({@code $2a$10$...}, 60 caracteres, con la sal aleatoria embebida), NUNCA
     * el password en texto plano. Lo escribe {@code UserFactory} al crear la cuenta y
     * {@code AuthenticationServiceImpl.changePassword} al cambiarla; no hay forma de recuperar el original.
     */
    @Column(nullable = false)
    private String password;

    @Column(name = "is_active", nullable = false)
    private boolean active;

    /** Requerido por JPA. */
    public User() {
    }

    public User(String firstName, String lastName, String username, String password, boolean active) {
        this.firstName = firstName;
        this.lastName = lastName;
        this.username = username;
        this.password = password;
        this.active = active;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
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

    /**
     * Activa o desactiva la cuenta. NO idempotente (Nota 9): pedir el estado en el que ya esta es
     * un conflicto, no un no-op. Vive aca, y no repetido en TraineeService y TrainerService,
     * porque activar/desactivar es una operacion sobre el USUARIO, sea trainee o trainer.
     *
     * @throws ConflictException si la cuenta ya esta en el estado pedido (HTTP 409).
     */
    public void changeActiveStatus(boolean active) {
        if (this.active == active) {
            throw new ConflictException("El usuario ya esta " + (active ? "activo" : "inactivo"));
        }
        this.active = active;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        User user = (User) o;
        // Una entidad sin id todavia (recien instanciada, aun no persistida) solo es igual a si
        // misma: dos "new User()" distintos NO son el mismo user aunque ambos tengan id == null.
        if (id == null || user.id == null) return false;
        return id.equals(user.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(getClass(), id);
    }

    /**
     * OJO: a proposito NO se incluye el password real aca. toString() es lo primero que termina en
     * un log ({@code log.info("Trainee creado: {}", trainee)}), y el criterio de logging del
     * enunciado exige no exponer datos sensibles.
     */
    @Override
    public String toString() {
        return "User{id=" + id +
                ", firstName='" + firstName + '\'' +
                ", lastName='" + lastName + '\'' +
                ", username='" + username + '\'' +
                ", password='****'" +
                ", active=" + active +
                '}';
    }
}
