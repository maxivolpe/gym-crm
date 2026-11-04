package com.gymcrm.testsupport.cucumber;

import com.gymcrm.testsupport.http.ApiResponse;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Los pasos que sirven para CUALQUIER servicio HTTP: mandar un pedido "a mano" y verificar la forma de la respuesta
 * (status, cabeceras, cuerpo de error, campos JSON). Viven una sola vez aca y los usan todos los modulos de test; lo
 * propio de cada servicio (sus usuarios, sus tokens, sus colas) esta en los pasos de ese modulo.
 *
 * <p>Estan escritos contra {@link ScenarioContext}, asi que no saben con quien hablan: cada modulo le da al contexto su
 * cliente HTTP.</p>
 */
public class HttpResponseSteps {

    private static final String TRANSACTION_ID_HEADER = "X-Transaction-Id";

    private final ScenarioContext context;

    public HttpResponseSteps(ScenarioContext context) {
        this.context = context;
    }

    // ---- pedidos "a mano": cuerpos rotos, metodos y tipos de contenido que el servicio no acepta ----

    @When("the client sends a {word} request to {string}")
    public void sendWithoutBody(String method, String path) {
        context.respondedWith(context.http().request(method, context.expand(path)).send());
    }

    @When("the client sends a {word} request to {string} with the JSON body:")
    public void sendJson(String method, String path, String body) {
        context.respondedWith(context.http().request(method, context.expand(path)).json(context.expand(body)).send());
    }

    @When("the client sends a {word} request to {string} with the plain text body {string}")
    public void sendPlainText(String method, String path, String body) {
        context.respondedWith(context.http().request(method, context.expand(path))
                .header("Content-Type", "text/plain").body(body).send());
    }

    // ---- el status y la forma del error ----

    @Then("the response status is {int}")
    public void statusIs(int expected) {
        assertThat(context.response().status()).as("status de %s", context.response()).isEqualTo(expected);
    }

    /** Un error del servicio es siempre un ProblemDetail (RFC 7807): status HTTP y el mismo numero en el cuerpo. */
    @Then("the response is a problem with status {int}")
    public void problemWithStatus(int expected) {
        ApiResponse response = context.response();
        assertThat(response.status()).as("status de %s", response).isEqualTo(expected);
        assertThat(response.<Integer>json("$.status")).as("campo status del ProblemDetail").isEqualTo(expected);
        assertThat(response.<String>json("$.detail")).as("detalle del ProblemDetail").isNotBlank();
    }

    /**
     * Para los casos en que el servicio reparte la misma situacion en dos codigos segun lo que sabe (por ejemplo, "no pude
     * conectar" y "la conexion se corto enviando"): sigue siendo un ProblemDetail y el codigo es uno de los dos.
     */
    @Then("the response is a problem with status {int} or {int}")
    public void problemWithOneOfStatuses(int first, int second) {
        ApiResponse response = context.response();
        assertThat(response.status()).as("status de %s", response).isIn(first, second);
        assertThat(response.<Integer>json("$.status")).as("campo status del ProblemDetail").isEqualTo(response.status());
        assertThat(response.<String>json("$.detail")).as("detalle del ProblemDetail").isNotBlank();
    }

    /** Para los endpoints publicos: no importa si el pedido salio bien, importa que la seguridad no lo frenara (ni 401 ni 403). */
    @Then("the request is not blocked by authentication")
    public void notBlockedByAuthentication() {
        assertThat(context.response().status()).as("respuesta: %s", context.response()).isNotIn(401, 403);
    }

    @Then("the problem reports the invalid field {string}")
    public void problemReportsField(String field) {
        assertThat(context.response().hasJson("$.errors." + field))
                .as("el ProblemDetail deberia nombrar el campo '%s': %s", field, context.response()).isTrue();
    }

    // ---- cabeceras ----

    @Then("the response has the header {string}")
    public void hasHeader(String header) {
        assertThat(context.response().header(header)).as("cabecera %s", header).isPresent();
    }

    @Then("the response header {string} contains {string}")
    public void headerContains(String header, String text) {
        assertThat(context.response().header(header)).as("cabecera %s", header).hasValueSatisfying(
                value -> assertThat(value).containsIgnoringCase(text));
    }

    @Then("the response header {string} is {string}")
    public void headerIs(String header, String expected) {
        assertThat(context.response().header(header)).as("cabecera %s", header).contains(expected);
    }

    @Then("the response header {string} is not {string}")
    public void headerIsNot(String header, String unexpected) {
        assertThat(context.response().header(header)).as("cabecera %s", header).isNotEqualTo(Optional.of(unexpected));
    }

    @Then("the response has no header {string}")
    public void hasNoHeader(String header) {
        assertThat(context.response().header(header)).as("cabecera %s", header).isEmpty();
    }

    // ---- el id con el que se rastrea el pedido en los logs ----

    /** Cada respuesta, buena o mala, lleva el id con el que se rastrea el pedido en los logs. */
    @Then("the response carries a transaction id")
    public void carriesTransactionId() {
        ApiResponse response = context.response();
        String fromHeader = response.header(TRANSACTION_ID_HEADER).orElse("");
        assertThat(fromHeader).as("cabecera %s", TRANSACTION_ID_HEADER).isNotBlank();
        if (response.hasJson("$.transactionId")) {
            assertThat(response.<String>json("$.transactionId")).isEqualTo(fromHeader);
        }
    }

    /** El error repite en su cuerpo el id de la cabecera: quien reporta un problema puede citarlo tal cual. */
    @Then("the problem reports the transaction id of the response")
    public void problemReportsTransactionId() {
        ApiResponse response = context.response();
        assertThat(response.<String>json("$.transactionId"))
                .isNotBlank().isEqualTo(response.header(TRANSACTION_ID_HEADER).orElseThrow());
    }

    /** Un solo id anotado por escenario: alcanza para comparar dos pedidos seguidos. */
    @When("the transaction id is noted")
    public void transactionIdIsNoted() {
        context.note(context.response().header(TRANSACTION_ID_HEADER).orElseThrow());
    }

    @Then("the transaction id differs from the one noted")
    public void transactionIdDiffers() {
        assertThat(context.response().header(TRANSACTION_ID_HEADER).orElseThrow()).isNotEqualTo(context.note());
    }

    // ---- el cuerpo ----

    @Then("the response body contains {string}")
    public void bodyContains(String text) {
        assertThat(context.response().body()).contains(text);
    }

    /** El cuerpo no contiene ese texto: sirve para asegurar que un error no filtra datos sensibles. */
    @Then("the response body does not contain {string}")
    public void bodyDoesNotContain(String text) {
        assertThat(context.response().body()).doesNotContain(text);
    }

    // ---- campos y listas, con expresiones JsonPath ----

    @Then("the response field {string} is {string}")
    public void fieldIs(String path, String expected) {
        assertThat(String.valueOf(context.response().<Object>json(path)))
                .as("campo %s de %s", path, context.response()).isEqualTo(expected);
    }

    @Then("the response list {string} has {int} item(s)")
    public void listHasSize(String path, int size) {
        assertThat(list(path)).as("lista %s de %s", path, context.response()).hasSize(size);
    }

    @Then("the response list {string} contains {string}")
    public void listContains(String path, String value) {
        assertThat(list(path)).as("lista %s de %s", path, context.response()).contains(value);
    }

    /** {@code $} es la lista entera cuando la respuesta es un arreglo JSON; {@code $[*].campo}, un campo de cada elemento. */
    private List<Object> list(String path) {
        return context.response().<List<Object>>json(path);
    }
}
