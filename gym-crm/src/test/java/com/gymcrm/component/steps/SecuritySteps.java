package com.gymcrm.component.steps;

import com.gymcrm.component.support.Account;
import com.gymcrm.component.support.ScenarioWorld;
import com.gymcrm.component.support.TokenForge;
import com.gymcrm.testsupport.http.ApiClient;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.springframework.jdbc.core.JdbcTemplate;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Requisitos no funcionales de seguridad: tokens que no son genuinos, esquemas de autenticacion, como se guarda el
 * password y CORS. Mira la base con JDBC solo para lo que ninguna respuesta HTTP puede mostrar (el hash guardado).
 */
public class SecuritySteps {

    private static final String BCRYPT_PREFIX = "$2a$10$";
    private static final int BCRYPT_LENGTH = 60;
    private static final long FORGED_TOKEN_VALIDITY_SECONDS = 600;

    private final ScenarioWorld world;
    private final JdbcTemplate jdbc;

    public SecuritySteps(ScenarioWorld world, JdbcTemplate jdbc) {
        this.world = world;
        this.jdbc = jdbc;
    }

    // ---- credenciales que no son las de la persona ----

    @When("someone reads the profile of {string} with a {string} token")
    public void readsWithForgedToken(String person, String kind) {
        Account account = world.account(person);
        Instant validUntil = world.clock().instant().plusSeconds(FORGED_TOKEN_VALIDITY_SECONDS);
        String token = switch (kind) {
            case "signed with another key" -> TokenForge.signedWithOtherKey(account.username(), validUntil);
            case "unsigned" -> TokenForge.unsigned(account.username(), validUntil);
            case "tampered" -> TokenForge.withTamperedSignature(account.token());
            case "malformed" -> "esto.no-es.un-jwt";
            default -> throw new IllegalArgumentException("Tipo de token desconocido: " + kind);
        };
        world.respondedWith(world.gym().send("GET", account.profilePath(), token, null));
    }

    @When("someone reads the profile of {string} with Basic credentials")
    public void readsWithBasicCredentials(String person) {
        Account account = world.account(person);
        String basic = Base64.getEncoder()
                .encodeToString((account.username() + ":" + account.password()).getBytes(StandardCharsets.UTF_8));
        world.respondedWith(world.gym().http().get(account.profilePath()).header("Authorization", "Basic " + basic).send());
    }

    /** El nombre del esquema ("Bearer") no distingue mayusculas, con el token de la persona. */
    @When("someone reads the profile of {string} with the authorization scheme {string}")
    public void readsWithScheme(String person, String scheme) {
        Account account = world.account(person);
        world.respondedWith(world.gym().http().get(account.profilePath())
                .header("Authorization", scheme + " " + account.token()).send());
    }

    // ---- el password guardado ----

    /** El hash BCrypt de factor 10 mide 60 caracteres y lleva la sal adentro: dos passwords iguales dan hashes distintos. */
    @Then("the stored password of {string} is a BCrypt hash different from the generated one")
    public void storedPasswordIsHashed(String person) {
        Account account = world.account(person);
        String stored = jdbc.queryForObject("select password from users where username = ?", String.class,
                account.username());
        assertThat(stored).startsWith(BCRYPT_PREFIX).hasSize(BCRYPT_LENGTH)
                .isNotEqualTo(account.password()).doesNotContain(account.password());
    }

    // ---- CORS: lo que un navegador pregunta antes de llamar desde otra pagina ----

    @When("a browser page from {string} asks which methods it may use on {string}")
    public void browserAsksPreflight(String origin, String path) {
        world.respondedWith(world.gym().http().request("OPTIONS", world.expand(path))
                .header("Origin", origin)
                .header("Access-Control-Request-Method", "GET")
                .header("Access-Control-Request-Headers", "authorization,content-type")
                .send());
    }

    @When("a browser page from {string} lets {string} read their own profile")
    public void browserReadsProfile(String origin, String person) {
        Account account = world.account(person);
        ApiClient.Request request = world.gym().http().get(account.profilePath()).bearer(account.token())
                .header("Origin", origin);
        world.respondedWith(request.send());
    }

    @When("a browser page from {string} calls the profile of {string} without a token")
    public void browserCallsWithoutToken(String origin, String person) {
        world.respondedWith(world.gym().http().get(world.account(person).profilePath()).header("Origin", origin).send());
    }
}
