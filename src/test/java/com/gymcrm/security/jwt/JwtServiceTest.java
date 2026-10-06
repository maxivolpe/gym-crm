package com.gymcrm.security.jwt;

import com.gymcrm.security.AuthenticatedUser;
import com.gymcrm.support.MutableClock;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtServiceTest {

    private static final String ISSUER = "gym-crm";
    // 64 bytes: HS256, HS384 y HS512 pueden firmar con esta clave (hace falta para probar el rechazo de otros algoritmos).
    private static final SecretKey KEY = Keys.hmacShaKeyFor(
            "una-clave-de-prueba-de-64-bytes-para-firmar-los-jwt-de-los-tests!!".getBytes(StandardCharsets.UTF_8));

    private MutableClock clock;
    private JwtService service;

    @BeforeEach
    void setUp() {
        clock = MutableClock.startingAt2026();
        service = serviceWith(KEY, Duration.ofMinutes(30), ISSUER);
    }

    private JwtService serviceWith(SecretKey key, Duration expiration, String issuer) {
        return new JwtService(key, new JwtProperties("ignorado-aca-va-la-key-directa", expiration, issuer), clock);
    }

    private static InvalidTokenException.Reason reasonOf(Runnable action) {
        return assertThrows(InvalidTokenException.class, action::run).getReason();
    }

    @Test
    void issue_yParse_devuelvenLaMismaIdentidad() {
        IssuedToken issued = service.issue("Ana.Lopez");

        AuthenticatedUser user = service.parse(issued.value());

        assertEquals("Ana.Lopez", user.username());
        assertFalse(user.tokenId().isBlank());
        assertEquals(issued.expiresAt(), user.expiresAt());
    }

    @Test
    void issue_calculaLaVigenciaDesdeLaConfiguracion() {
        IssuedToken issued = service.issue("Ana.Lopez");

        assertEquals(clock.instant(), issued.issuedAt());
        assertEquals(clock.instant().plus(Duration.ofMinutes(30)), issued.expiresAt());
        assertEquals(1800, issued.expiresInSeconds());
    }

    @Test
    void issue_trunca_alSegundo_porqueElJwtNoGuardaMilisegundos() {
        clock.advance(Duration.ofMillis(789));

        IssuedToken issued = service.issue("Ana.Lopez");

        assertEquals(Instant.parse("2026-01-15T10:00:00Z"), issued.issuedAt());
        assertEquals(issued.expiresAt(), service.parse(issued.value()).expiresAt());
    }

    @Test
    void issue_cadaTokenTieneUnIdUnico() {
        String first = service.parse(service.issue("Ana.Lopez").value()).tokenId();
        String second = service.parse(service.issue("Ana.Lopez").value()).tokenId();

        assertNotEquals(first, second);
    }

    @Test
    void issue_elPayloadSoloLlevaLosClaimsEsperados_sinDatosSensibles() {
        String token = service.issue("Ana.Lopez").value();

        String payload = new String(Base64.getUrlDecoder().decode(token.split("\\.")[1]), StandardCharsets.UTF_8);

        assertTrue(payload.contains("\"sub\":\"Ana.Lopez\""));
        assertTrue(payload.contains("\"iss\":\"gym-crm\""));
        assertTrue(payload.contains("\"jti\""));
        assertTrue(payload.contains("\"exp\""));
        assertFalse(payload.toLowerCase().contains("password"));
    }

    @Test
    void parse_tokenVencido_lanzaExpired() {
        String token = service.issue("Ana.Lopez").value();
        clock.advance(Duration.ofMinutes(30).plusSeconds(1));

        assertEquals(InvalidTokenException.Reason.EXPIRED, reasonOf(() -> service.parse(token)));
    }

    @Test
    void parse_tokenJustoAntesDeVencer_sigueValido() {
        String token = service.issue("Ana.Lopez").value();
        clock.advance(Duration.ofMinutes(29).plusSeconds(59));

        assertEquals("Ana.Lopez", service.parse(token).username());
    }

    @Test
    void parse_tokenFirmadoConOtraClave_lanzaInvalid() {
        SecretKey otraClave = Keys.hmacShaKeyFor(
                "otra-clave-completamente-distinta-de-64-bytes-para-probar-la-firma!!".getBytes(StandardCharsets.UTF_8));
        String token = serviceWith(otraClave, Duration.ofMinutes(30), ISSUER).issue("Ana.Lopez").value();

        assertEquals(InvalidTokenException.Reason.INVALID, reasonOf(() -> service.parse(token)));
    }

    @Test
    void parse_payloadAdulterado_lanzaInvalid() {
        String[] parts = service.issue("Ana.Lopez").value().split("\\.");
        String forgedPayload = Base64.getUrlEncoder().withoutPadding().encodeToString(
                ("{\"sub\":\"John.Doe\",\"iss\":\"gym-crm\",\"jti\":\"x\",\"exp\":4102444800}")
                        .getBytes(StandardCharsets.UTF_8));
        String forged = parts[0] + "." + forgedPayload + "." + parts[2];

        assertEquals(InvalidTokenException.Reason.INVALID, reasonOf(() -> service.parse(forged)));
    }

    @Test
    void parse_tokenSinFirma_algNone_lanzaInvalid() {
        String unsigned = Jwts.builder().subject("Ana.Lopez").issuer(ISSUER).id("1")
                .expiration(Date.from(clock.instant().plusSeconds(600))).compact();

        assertEquals(InvalidTokenException.Reason.INVALID, reasonOf(() -> service.parse(unsigned)));
    }

    @Test
    void parse_otroAlgoritmoHmac_lanzaInvalid() {
        String hs512 = Jwts.builder().subject("Ana.Lopez").issuer(ISSUER).id("1")
                .expiration(Date.from(clock.instant().plusSeconds(600)))
                .signWith(KEY, Jwts.SIG.HS512).compact();

        assertEquals(InvalidTokenException.Reason.INVALID, reasonOf(() -> service.parse(hs512)));
    }

    @Test
    void parse_emisorDistinto_lanzaInvalid() {
        String token = serviceWith(KEY, Duration.ofMinutes(30), "otro-emisor").issue("Ana.Lopez").value();

        assertEquals(InvalidTokenException.Reason.INVALID, reasonOf(() -> service.parse(token)));
    }

    @Test
    void parse_tokenSinExpiracion_lanzaInvalid() {
        String forever = Jwts.builder().subject("Ana.Lopez").issuer(ISSUER).id("1")
                .signWith(KEY, Jwts.SIG.HS256).compact();

        assertEquals(InvalidTokenException.Reason.INVALID, reasonOf(() -> service.parse(forever)));
    }

    @Test
    void parse_tokenSinJti_lanzaInvalid() {
        String noJti = Jwts.builder().subject("Ana.Lopez").issuer(ISSUER)
                .expiration(Date.from(clock.instant().plusSeconds(600)))
                .signWith(KEY, Jwts.SIG.HS256).compact();

        assertEquals(InvalidTokenException.Reason.INVALID, reasonOf(() -> service.parse(noJti)));
    }

    @Test
    void parse_tokenSinSubject_lanzaInvalid() {
        String noSubject = Jwts.builder().issuer(ISSUER).id("1")
                .expiration(Date.from(clock.instant().plusSeconds(600)))
                .signWith(KEY, Jwts.SIG.HS256).compact();

        assertEquals(InvalidTokenException.Reason.INVALID, reasonOf(() -> service.parse(noSubject)));
    }

    @Test
    void parse_basuraNulaOVacia_lanzaInvalid() {
        assertEquals(InvalidTokenException.Reason.INVALID, reasonOf(() -> service.parse("esto.no.es-un-jwt")));
        assertEquals(InvalidTokenException.Reason.INVALID, reasonOf(() -> service.parse("")));
        assertEquals(InvalidTokenException.Reason.INVALID, reasonOf(() -> service.parse(null)));
    }

    @Test
    void constructor_rechazaExpiracionNoPositiva() {
        assertThrows(IllegalArgumentException.class, () -> serviceWith(KEY, Duration.ZERO, ISSUER));
        assertThrows(IllegalArgumentException.class, () -> serviceWith(KEY, Duration.ofMinutes(-1), ISSUER));
        assertThrows(IllegalArgumentException.class, () -> serviceWith(KEY, null, ISSUER));
    }

    @Test
    void constructor_rechazaEmisorVacio() {
        assertThrows(IllegalArgumentException.class, () -> serviceWith(KEY, Duration.ofMinutes(30), " "));
        assertThrows(IllegalArgumentException.class, () -> serviceWith(KEY, Duration.ofMinutes(30), null));
    }
}
