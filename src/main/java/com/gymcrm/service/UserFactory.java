package com.gymcrm.service;

import com.gymcrm.domain.User;
import com.gymcrm.util.CredentialsGenerator;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Crea el {@link User} de un perfil nuevo (Trainee o Trainer): genera username y password con
 * {@link CredentialsGenerator} -sin modificar sus reglas- y guarda el password HASHEADO. Concentrar
 * el hasheo aca, y no repetirlo en {@code TraineeServiceImpl} y {@code TrainerServiceImpl}, deja un
 * unico punto por el que un password puede llegar a la base: imposible que un servicio se olvide de
 * hashear.
 */
@Component
public class UserFactory {

    private final CredentialsGenerator credentialsGenerator;
    private final PasswordEncoder passwordEncoder;

    public UserFactory(CredentialsGenerator credentialsGenerator, PasswordEncoder passwordEncoder) {
        this.credentialsGenerator = credentialsGenerator;
        this.passwordEncoder = passwordEncoder;
    }

    /**
     * @return el User listo para persistir (con el password hasheado) y el password en texto plano,
     *         que hay que entregar al usuario porque despues no se puede recuperar.
     */
    public Registered<User> newUser(String firstName, String lastName) {
        String username = credentialsGenerator.generateUsername(firstName, lastName);
        String rawPassword = credentialsGenerator.generatePassword();
        User user = new User(firstName, lastName, username, passwordEncoder.encode(rawPassword), true);
        return new Registered<>(user, rawPassword);
    }
}
