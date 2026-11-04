package com.gymcrm.workload.component.support;

import com.gymcrm.testsupport.broker.EmbeddedTestBroker;
import com.gymcrm.testsupport.cucumber.AbstractScenarioWorld;
import com.gymcrm.testsupport.http.ApiClient;
import com.gymcrm.testsupport.queue.DeadLetterContext;
import com.gymcrm.testsupport.queue.DeadLetters;
import com.gymcrm.testsupport.queue.QueueProbe;
import com.gymcrm.workload.support.TestTokens;

import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Todo lo que un escenario necesita recordar entre sus pasos: los trainers de los que habla, el ultimo token que uso y las
 * herramientas para hablarle al servicio (HTTP y cola); la ultima respuesta, el dato anotado y los nombres unicos los da
 * {@link AbstractScenarioWorld}. Se crea de nuevo para CADA escenario.
 *
 * <p><b>Nombres unicos.</b> Los trainers se buscan por nombre y apellido EXACTOS, y todos los escenarios comparten la
 * misma base: si dos hablaran de "Carlos Diaz" verian los datos del otro. El feature habla de "Carlos Diaz" y este mundo le
 * agrega al apellido el sufijo del escenario; los pasos hacen esa traduccion y el feature no se entera.</p>
 */
public class ScenarioWorld extends AbstractScenarioWorld implements DeadLetterContext {

    public static final String UPDATES_QUEUE = "trainer-workload.updates";
    public static final String DEAD_LETTER_QUEUE = EmbeddedTestBroker.DEAD_LETTER_PREFIX + UPDATES_QUEUE;
    // Alcanza para los reintentos mas largos (6 con esperas de hasta 1 s y 0,5 s para encontrar a Mongo en cada uno).
    private static final Duration DEAD_LETTER_PATIENCE = Duration.ofSeconds(40);
    // "Carlos Diaz" o "Carlos Diaz (homonimo)": el calificativo entre parentesis distingue a dos trainers con el mismo nombre.
    private static final Pattern ALIAS = Pattern.compile("^(\\S+) (\\S+)(?: \\((\\w+)\\))?$");

    private final ApiClient http;
    private final QueueProbe queue;
    private final TestTokens tokens;
    // La DLQ es de todos los escenarios: cada uno mira solo los mensajes que lleven SU id de transaccion.
    private final DeadLetters deadLetters;
    private String lastToken;

    public ScenarioWorld(int port, QueueProbe queue, TestTokens tokens) {
        this.http = new ApiClient("http://localhost:" + port);
        this.queue = queue;
        this.tokens = tokens;
        this.deadLetters = new DeadLetters(queue, DEAD_LETTER_QUEUE, OWNER_PROPERTY, scenarioId(), DEAD_LETTER_PATIENCE);
    }

    @Override
    public ApiClient http() {
        return http;
    }

    public QueueProbe queue() {
        return queue;
    }

    public TestTokens tokens() {
        return tokens;
    }

    @Override
    public DeadLetters deadLetters() {
        return deadLetters;
    }

    /**
     * El trainer de este escenario que se llama {@code alias}: {@code "Carlos Diaz"} es Carlos, de apellido
     * {@code Diazkqzvta}, con username {@code Carlos.Diazkqzvta}. Con un calificativo, {@code "Carlos Diaz (homonimo)"} es
     * OTRA persona con el mismo nombre y apellido y un username distinto ({@code Carlos.Diazkqzvta.homonimo}).
     */
    public Trainer trainer(String alias) {
        Matcher parts = ALIAS.matcher(alias);
        if (!parts.matches()) {
            throw new IllegalArgumentException("El trainer debe nombrarse 'Nombre Apellido' (con un calificativo opcional "
                    + "entre parentesis): " + alias);
        }
        String lastName = parts.group(2) + suffix();
        String qualifier = parts.group(3) == null ? "" : "." + parts.group(3);
        return new Trainer(parts.group(1) + "." + lastName + qualifier, parts.group(1), lastName);
    }

    /** Identifica a este escenario en lo que publica (propiedad {@code transactionId}): asi se reconocen sus mensajes en la DLQ y en los logs. */
    public String scenarioId() {
        return "component-" + suffix();
    }

    /** Recuerda el ultimo token que uso el escenario, para poder afirmar despues que no quedo escrito en ningun log. */
    public void usedToken(String token) {
        this.lastToken = token;
    }

    public String lastToken() {
        if (lastToken == null) {
            throw new IllegalStateException("El escenario no uso ningun token");
        }
        return lastToken;
    }

    /** Cada {@code {Nombre Apellido}} del texto es el username de ese trainer en este escenario. */
    @Override
    protected String resolvePlaceholder(String name) {
        return trainer(name).username();
    }
}
