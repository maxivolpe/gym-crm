package com.gymcrm.integration.workload;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import io.jsonwebtoken.security.SignatureException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * El emisor se verifica con la misma libreria que lo firma (jjwt) y con el secreto compartido, tal como
 * lo haria el otro servicio. La prueba contra el trainer-workload-service REAL, por HTTP, esta en el
 * recorrido de punta a punta de la Etapa 5.
 */
class ServiceTokenIssuerTest {

    private static final String SECRET = "unit-test-secret-0123456789-abcdefghijklmnop";
    private static final Instant NOW = Instant.parse("2026-10-16T12:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private final ServiceJwtProperties properties = new ServiceJwtProperties(SECRET, "gym-crm",
            "trainer-workload-service", Duration.ofMinutes(2));
    private final ServiceTokenIssuer issuer = new ServiceTokenIssuer(properties, CLOCK);

    @Test
    @DisplayName("el token lleva emisor, quien llama, destinatario, permiso y vigencia")
    void issue_traeLosClaimsDelContrato() {
        Claims claims = parse(issuer.issue(ServiceTokenIssuer.SCOPE_WORKLOAD_WRITE), SECRET, CLOCK);

        assertThat(claims.getIssuer()).isEqualTo("gym-crm");
        assertThat(claims.getSubject()).isEqualTo("gym-crm");
        assertThat(claims.getAudience()).containsExactly("trainer-workload-service");
        assertThat(claims.get("scope", String.class)).isEqualTo("workload:write");
        assertThat(claims.getIssuedAt().toInstant()).isEqualTo(NOW);
        assertThat(claims.getExpiration().toInstant()).isEqualTo(NOW.plus(Duration.ofMinutes(2)));
        assertThat(claims.getId()).isNotBlank();
    }

    @Test
    @DisplayName("cada token tiene un id (jti) distinto")
    void issue_cadaTokenTieneSuPropioId() {
        String first = parse(issuer.issue("workload:write"), SECRET, CLOCK).getId();
        String second = parse(issuer.issue("workload:write"), SECRET, CLOCK).getId();

        assertThat(first).isNotEqualTo(second);
    }

    @Test
    @DisplayName("varios scopes viajan en un solo claim separados por espacio (formato OAuth2)")
    void issue_variosScopes_seUnenConEspacio() {
        Claims claims = parse(issuer.issue("workload:write", "workload:read"), SECRET, CLOCK);

        assertThat(claims.get("scope", String.class)).isEqualTo("workload:write workload:read");
    }

    @Test
    @DisplayName("un token sin ningun permiso no se emite")
    void issue_sinScopes_loRechaza() {
        assertThatThrownBy(issuer::issue).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> issuer.issue((String[]) null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("el token solo se verifica con el secreto compartido")
    void issue_conOtroSecreto_noVerifica() {
        String token = issuer.issue("workload:write");

        assertThatThrownBy(() -> parse(token, "otro-secreto-distinto-0123456789-abcdefghij", CLOCK))
                .isInstanceOf(SignatureException.class);
    }

    @Test
    @DisplayName("el token vence a los 2 minutos")
    void issue_vence() {
        String token = issuer.issue("workload:write");
        Clock later = Clock.fixed(NOW.plus(Duration.ofMinutes(3)), ZoneOffset.UTC);

        assertThatThrownBy(() -> parse(token, SECRET, later)).isInstanceOf(ExpiredJwtException.class);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    @DisplayName("sin secreto no arranca, y el mensaje nombra la variable de entorno")
    void secretoFaltante_noArranca(String missing) {
        ServiceJwtProperties noSecret = new ServiceJwtProperties(missing, "gym-crm", "trainer-workload-service",
                Duration.ofMinutes(2));

        assertThatThrownBy(() -> new ServiceTokenIssuer(noSecret, CLOCK))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("SERVICE_JWT_SECRET");
    }

    @Test
    @DisplayName("un secreto de menos de 32 bytes se rechaza sin imprimir su valor")
    void secretoCorto_seRechazaSinMostrarloEnElMensaje() {
        String shortSecret = "corto-pero-secreto";
        ServiceJwtProperties tooShort = new ServiceJwtProperties(shortSecret, "gym-crm", "trainer-workload-service",
                Duration.ofMinutes(2));

        assertThatThrownBy(() -> new ServiceTokenIssuer(tooShort, CLOCK))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("demasiado corto")
                .hasMessageNotContaining(shortSecret);
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -60})
    @DisplayName("la vigencia tiene que ser positiva")
    void ttlNoPositivo_noArranca(long seconds) {
        ServiceJwtProperties badTtl = new ServiceJwtProperties(SECRET, "gym-crm", "trainer-workload-service",
                Duration.ofSeconds(seconds));

        assertThatThrownBy(() -> new ServiceTokenIssuer(badTtl, CLOCK))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ttl");
    }

    @Test
    @DisplayName("el toString de la configuracion no imprime el secreto")
    void properties_toStringOcultaElSecreto() {
        assertThat(properties.toString()).doesNotContain(SECRET).contains("secret=****");
    }

    // ---- que el bean exista (o no) segun la configuracion ---------------------------------------

    private static ApplicationContextRunner runnerWith(ServiceJwtProperties props) {
        return new ApplicationContextRunner()
                .withUserConfiguration(ServiceTokenIssuer.class)
                .withBean(Clock.class, () -> CLOCK)
                .withBean(ServiceJwtProperties.class, () -> props);
    }

    private static ServiceJwtProperties withoutSecret() {
        return new ServiceJwtProperties(null, "gym-crm", "trainer-workload-service", Duration.ofMinutes(2));
    }

    @Test
    @DisplayName("por defecto (sin la propiedad enabled) el emisor se crea")
    void conf_porDefecto_seCrea() {
        runnerWith(properties).run(context -> assertThat(context).hasSingleBean(ServiceTokenIssuer.class));
    }

    @Test
    @DisplayName("con enabled=false no se crea ningun emisor y no hace falta el secreto")
    void conf_deshabilitado_noSeCrea() {
        runnerWith(withoutSecret()).withPropertyValues("gymcrm.integration.workload.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(ServiceTokenIssuer.class));
    }

    @Test
    @DisplayName("habilitado y sin secreto, la aplicacion no arranca")
    void conf_habilitadoSinSecreto_fallaElArranque() {
        runnerWith(withoutSecret()).withPropertyValues("gymcrm.integration.workload.enabled=true")
                .run(context -> assertThat(context).hasFailed());
    }

    private static Claims parse(String token, String secret, Clock clock) {
        SecretKey key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        return Jwts.parser().verifyWith(key).clock(() -> Date.from(clock.instant())).build()
                .parseSignedClaims(token).getPayload();
    }
}
