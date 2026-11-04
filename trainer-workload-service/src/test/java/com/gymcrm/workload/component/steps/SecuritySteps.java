package com.gymcrm.workload.component.steps;

import com.gymcrm.workload.component.support.ScenarioWorld;
import com.gymcrm.workload.support.TestTokens;
import io.cucumber.java.en.When;

/**
 * Seguridad entre servicios: quien consulta presenta un JWT de servicio y cada defecto posible del token tiene su nombre
 * aca. Cada token roto tiene UN solo defecto (ver {@link TestTokens}): asi, si el servicio lo acepta, se sabe cual fue la
 * validacion que falto.
 */
public class SecuritySteps {

    private final ScenarioWorld world;

    public SecuritySteps(ScenarioWorld world) {
        this.world = world;
    }

    @When("a client with a {string} token sends a {word} request to {string}")
    public void sendsWithToken(String kind, String method, String path) {
        String token = token(kind);
        world.usedToken(token);
        world.respondedWith(world.http().request(method, world.expand(path)).bearer(token).send());
    }

    private String token(String kind) {
        TestTokens tokens = world.tokens();
        return switch (kind) {
            case "reader" -> tokens.reader();
            case "valid but without the read scope" -> tokens.valid("workload:write");
            case "expired" -> tokens.expired();
            case "issued by someone else" -> tokens.wrongIssuer();
            case "meant for another service" -> tokens.wrongAudience();
            case "without audience" -> tokens.withoutAudience();
            case "without expiration" -> tokens.withoutExpiration();
            case "without subject" -> tokens.withoutSubject();
            case "signed with another key" -> tokens.signedWithOtherKey();
            case "signed with another algorithm" -> tokens.signedWithHs384();
            case "unsigned" -> tokens.unsigned();
            case "malformed" -> tokens.malformed();
            default -> throw new IllegalArgumentException("Tipo de token desconocido: " + kind);
        };
    }
}
