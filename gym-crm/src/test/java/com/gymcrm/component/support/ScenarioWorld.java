package com.gymcrm.component.support;

import com.gymcrm.support.MutableClock;
import com.gymcrm.testsupport.api.GymApi;
import com.gymcrm.testsupport.cucumber.AbstractScenarioWorld;
import com.gymcrm.testsupport.http.ApiClient;
import com.gymcrm.testsupport.queue.QueueProbe;

import java.util.HashMap;
import java.util.Map;

/**
 * Todo lo que un escenario necesita recordar entre sus pasos: las cuentas que fue creando y las herramientas para hablarle
 * al servicio, mover el reloj y leer la cola (la ultima respuesta, el dato anotado y los nombres unicos los da
 * {@link AbstractScenarioWorld}). Se crea de nuevo para CADA escenario.
 *
 * <p><b>Nombres unicos.</b> Los usernames salen de "nombre.apellido" y un duplicado recibe un numero de serie, asi que si
 * dos escenarios registraran a "Ana Lopez" se pisarian los usernames. El feature habla de "Ana Lopez" y este mundo le agrega
 * al apellido el sufijo del escenario ({@link #unique}); los pasos hacen esa traduccion y el feature no se entera.</p>
 */
public class ScenarioWorld extends AbstractScenarioWorld {

    private final GymApi gym;
    private final MutableClock clock;
    private final QueueProbe queue;
    private final Map<String, Account> accounts = new HashMap<>();

    public ScenarioWorld(int port, MutableClock clock, QueueProbe queue) {
        this.gym = new GymApi(new ApiClient("http://localhost:" + port));
        this.clock = clock;
        this.queue = queue;
    }

    public GymApi gym() {
        return gym;
    }

    @Override
    public ApiClient http() {
        return gym.http();
    }

    public MutableClock clock() {
        return clock;
    }

    public QueueProbe queue() {
        return queue;
    }

    /**
     * El nombre del feature + el sufijo de este escenario: {@code "Lopez"} -> {@code "Lopezkqzvta"}. Un nombre vacio o en
     * blanco se deja igual: es justamente lo que un escenario de validacion quiere mandar.
     */
    public String unique(String name) {
        return name.isBlank() ? name : name + suffix();
    }

    /** Un nombre unico de EXACTAMENTE {@code length} caracteres (el sufijo incluido), para probar los limites de largo. */
    public String uniqueOfLength(int length) {
        return "L".repeat(length - suffix().length()) + suffix();
    }

    /**
     * Recuerda la cuenta de {@code alias} (por ejemplo {@code "Ana Lopez"}) para los pasos siguientes. La PRIMERA que se
     * registra bajo un alias es la de esa persona: un segundo alta con el mismo nombre (un homonimo) no la reemplaza.
     */
    public void remember(String alias, Account account) {
        accounts.putIfAbsent(alias, account);
    }

    public Account account(String alias) {
        Account account = accounts.get(alias);
        if (account == null) {
            throw new IllegalStateException("El escenario no registro a '" + alias + "'; registrados: " + accounts.keySet());
        }
        return account;
    }

    /**
     * El username de {@code person} si el escenario la registro; si nunca existio (un trainer inventado, para probar el
     * 404) devuelve un nombre unico que tampoco existe en la base.
     */
    public String usernameOf(String person) {
        Account account = accounts.get(person);
        return account != null ? account.username() : unique(person);
    }

    /** {@code /api/trainees/{Ana Lopez}/trainings}: cada {@code {Nombre}} es el username de una persona YA registrada. */
    @Override
    protected String resolvePlaceholder(String name) {
        return account(name).username();
    }
}
