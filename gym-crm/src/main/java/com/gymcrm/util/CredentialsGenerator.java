package com.gymcrm.util;

import com.gymcrm.dao.TraineeDao;
import com.gymcrm.dao.TrainerDao;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Centraliza la regla de negocio del punto 7 del enunciado: como se calculan username y
 * password para un nuevo Trainee o Trainer. Vive en un solo lugar (y no duplicada en
 * TraineeServiceImpl y TrainerServiceImpl) para respetar DRY: ambos Services la usan.
 *
 * <p>El chequeo de "ya existe un username igual" mira TANTO trainees como trainers: el
 * enunciado dice "ya existe Trainer O Trainee con el mismo par nombre/apellido", lo que implica
 * que username es un namespace compartido entre las dos entidades (tiene sentido: ambas son
 * "User" y probablemente comparten el mismo login). Por eso este componente depende de los dos
 * DAOs.</p>
 */
@Component
public class CredentialsGenerator {

    private static final Logger log = LoggerFactory.getLogger(CredentialsGenerator.class);

    private static final String USERNAME_SEPARATOR = ".";
    private static final int PASSWORD_LENGTH = 10;
    private static final String PASSWORD_ALPHABET =
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";

    // SecureRandom en vez de Random: son credenciales de acceso, asi que aunque este sea un
    // ejercicio, vale la pena no usar un generador pseudo-aleatorio predecible.
    private final SecureRandom random = new SecureRandom();

    // Dependencias obligatorias -> constructor injection: quedan final, no se pueden "olvidar" y
    // el constructor documenta de que depende esta clase. Con un unico constructor Spring inyecta
    // solo, sin necesidad de @Autowired.
    private final TraineeDao traineeDao;
    private final TrainerDao trainerDao;

    /**
     * Usernames ya entregados por este generador que quiza todavia no llegaron al Map del DAO
     * (el create() ocurre despues, en el Service). {@link ConcurrentHashMap#newKeySet()} es un
     * Set respaldado por ConcurrentHashMap: su {@code add(x)} es la operacion atomica
     * "comproba-y-reserva" — de dos llamadas concurrentes con el mismo candidato, exactamente una
     * recibe {@code true}. Asi cerramos el clasico check-then-act partido en dos pasos
     * ({@code if (!existe) { crear }}) que una coleccion thread-safe, por si sola, NO protege:
     * dos requests podrian pasar el "no existe" a la vez y crear el mismo username. Con una base
     * de datos real esto lo resolveria un UNIQUE + transaccion.
     */
    private final Set<String> reservedUsernames = ConcurrentHashMap.newKeySet();

    public CredentialsGenerator(TraineeDao traineeDao, TrainerDao trainerDao) {
        this.traineeDao = traineeDao;
        this.trainerDao = trainerDao;
    }

    /**
     * "firstName.lastName", y si ya existe le agrega un numero de serie al final
     * (John.Smith, John.Smith1, John.Smith2, ...). El username elegido queda reservado de forma
     * atomica antes de devolverlo, para que dos altas simultaneas no se lo lleven las dos.
     */
    public String generateUsername(String firstName, String lastName) {
        String baseUsername = firstName + USERNAME_SEPARATOR + lastName;
        String candidate = baseUsername;
        int serial = 0;
        while (!tryReserve(candidate)) {
            serial++;
            candidate = baseUsername + serial;
        }
        if (serial > 0) {
            log.debug("Username '{}' ya existia, se genero '{}' en su lugar", baseUsername, candidate);
        }
        return candidate;
    }

    /**
     * Intenta quedarse con {@code candidate}. Devuelve {@code true} solo si esta llamada lo
     * reservo (estaba libre en ambos DAOs y nadie mas lo tenia reservado). El {@code add()} al
     * Set concurrente es el unico punto que decide el ganador ante dos altas simultaneas con el
     * mismo nombre.
     */
    private boolean tryReserve(String candidate) {
        if (traineeDao.usernameExists(candidate) || trainerDao.usernameExists(candidate)) {
            return false;
        }
        return reservedUsernames.add(candidate);
    }

    /** String aleatorio de 10 caracteres alfanumericos. */
    public String generatePassword() {
        StringBuilder password = new StringBuilder(PASSWORD_LENGTH);
        for (int i = 0; i < PASSWORD_LENGTH; i++) {
            int index = random.nextInt(PASSWORD_ALPHABET.length());
            password.append(PASSWORD_ALPHABET.charAt(index));
        }
        return password.toString();
    }
}
