package com.gymcrm.integration.support;

import com.gymcrm.integration.platform.Platform;
import com.gymcrm.testsupport.cucumber.AbstractScenarioWorld;
import com.gymcrm.testsupport.http.ApiClient;
import com.gymcrm.testsupport.queue.DeadLetterContext;
import com.gymcrm.testsupport.queue.DeadLetters;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Todo lo que un escenario necesita recordar entre sus pasos: las personas que registro y la plataforma con la que habla
 * (la ultima respuesta, el dato anotado y los nombres unicos los da {@link AbstractScenarioWorld}). PicoContainer crea uno
 * NUEVO por escenario y se lo entrega a los pasos por constructor.
 *
 * <p><b>Nombres unicos.</b> Toda la plataforma (la base de gym-crm, la de trainer-workload-service) es compartida por los
 * escenarios de la corrida. Para que no se pisen (FIRST), el feature habla de "Ana Lopez" y este mundo registra a
 * {@code Ana} con el apellido {@code Lopez} mas un sufijo propio del escenario: los pasos hacen la traduccion y el feature no
 * se entera. El username que usan los demas servicios es el que gym-crm devuelve al dar de alta.</p>
 *
 * <p>Los pasos genericos de status y cabeceras ({@code HttpResponseSteps}) hablan con gym-crm, que es el servicio "de cara al
 * usuario"; trainer-workload-service tiene sus propios pasos de consulta.</p>
 */
public class IntegrationWorld extends AbstractScenarioWorld implements DeadLetterContext {

    private static final Pattern COACH = Pattern.compile("Coach\\d+ Group");
    // Alcanza para los reintentos mas largos del servicio antes de mandar un mensaje a la DLQ.
    private static final Duration DEAD_LETTER_PATIENCE = Duration.ofSeconds(60);

    private final Platform platform = Platform.get();
    private final Map<String, Account> accounts = new LinkedHashMap<>();
    // La DLQ es de toda la corrida: cada escenario mira solo los mensajes que lleven SU id de transaccion.
    private final DeadLetters deadLetters = new DeadLetters(platform.queue(), Platform.DEAD_LETTER_QUEUE, OWNER_PROPERTY,
            scenarioId(), DEAD_LETTER_PATIENCE);

    public Platform platform() {
        return platform;
    }

    @Override
    public ApiClient http() {
        return platform.gymHttp();
    }

    @Override
    public DeadLetters deadLetters() {
        return deadLetters;
    }

    /** El apellido con que se registra a alguien: el del feature mas el sufijo de este escenario. */
    public String lastNameOf(String alias) {
        return splitAlias(alias)[1] + suffix();
    }

    public String firstNameOf(String alias) {
        return splitAlias(alias)[0];
    }

    public void remember(Account account) {
        accounts.put(account.alias(), account);
    }

    /** El alias del entrenador N de un escenario de escalado: {@code Coach3 Group}. */
    public static String coachAlias(int number) {
        return "Coach" + number + " Group";
    }

    /** Los entrenadores registrados con "N coaches are registered", en orden de alta. */
    public List<Account> coaches() {
        return accounts.values().stream().filter(account -> COACH.matcher(account.alias()).matches()).toList();
    }

    public Account account(String alias) {
        Account account = accounts.get(alias);
        if (account == null) {
            throw new IllegalStateException("En este escenario nadie se llama '" + alias + "': falta registrarlo. Registrados: "
                    + accounts.keySet());
        }
        return account;
    }

    /** Identifica a este escenario en lo que publica en la cola (propiedad {@code transactionId}): asi se reconocen sus mensajes. */
    public String scenarioId() {
        return "integration-" + suffix();
    }

    /** Cada {@code {Nombre Apellido}} del texto es el username que gym-crm le dio a esa persona. */
    @Override
    protected String resolvePlaceholder(String name) {
        return account(name).username();
    }

    private static String[] splitAlias(String alias) {
        String[] parts = alias.trim().split(" ");
        if (parts.length != 2) {
            throw new IllegalArgumentException("La persona debe nombrarse 'Nombre Apellido': " + alias);
        }
        return parts;
    }
}
