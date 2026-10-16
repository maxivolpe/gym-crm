package com.gymcrm.workload.support;

import com.gymcrm.workload.security.ServiceJwtProperties;
import com.gymcrm.workload.security.WorkloadScopes;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import com.nimbusds.jwt.SignedJWT;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

/**
 * Fabrica los tokens de los tests: uno VALIDO (lo que mandaria gym-crm) y una coleccion de tokens
 * rotos de formas distintas, cada uno con UN solo defecto, para probar que el servicio rechaza cada uno.
 * Usa Nimbus JOSE, la misma libreria con la que Spring los verifica, y firma con el secreto de los tests.
 */
public final class TestTokens {

    private static final String SERVICE = "gym-crm";

    private final byte[] secret;
    private final String issuer;
    private final String audience;

    private TestTokens(byte[] secret, String issuer, String audience) {
        this.secret = secret;
        this.issuer = issuer;
        this.audience = audience;
    }

    public static TestTokens from(ServiceJwtProperties properties) {
        return new TestTokens(properties.secret().getBytes(StandardCharsets.UTF_8), properties.issuer(),
                properties.audience());
    }

    // ---- tokens validos -------------------------------------------------------------------------

    /** Token que puede registrar avisos (scope workload:write). */
    public String writer() {
        return valid(WorkloadScopes.WRITE);
    }

    /** Token que solo puede consultar (scope workload:read). */
    public String reader() {
        return valid(WorkloadScopes.READ);
    }

    public String valid(String scope) {
        return build(issuer, List.of(audience), SERVICE, scope, Instant.now().plusSeconds(120), secret,
                JWSAlgorithm.HS256);
    }

    // ---- tokens que el servicio tiene que rechazar (401) ---------------------------------------

    public String expired() {
        return build(issuer, List.of(audience), SERVICE, WorkloadScopes.WRITE, Instant.now().minusSeconds(600),
                secret, JWSAlgorithm.HS256);
    }

    public String wrongIssuer() {
        return build("otro-emisor", List.of(audience), SERVICE, WorkloadScopes.WRITE,
                Instant.now().plusSeconds(120), secret, JWSAlgorithm.HS256);
    }

    public String wrongAudience() {
        return build(issuer, List.of("otro-servicio"), SERVICE, WorkloadScopes.WRITE,
                Instant.now().plusSeconds(120), secret, JWSAlgorithm.HS256);
    }

    /** Como un token de usuario de gym-crm: firmado y con emisor correcto, pero sin destinatario. */
    public String withoutAudience() {
        return build(issuer, null, SERVICE, WorkloadScopes.WRITE, Instant.now().plusSeconds(120), secret,
                JWSAlgorithm.HS256);
    }

    /** Sin vencimiento valdria para siempre. */
    public String withoutExpiration() {
        return build(issuer, List.of(audience), SERVICE, WorkloadScopes.WRITE, null, secret, JWSAlgorithm.HS256);
    }

    public String withoutSubject() {
        return build(issuer, List.of(audience), null, WorkloadScopes.WRITE, Instant.now().plusSeconds(120), secret,
                JWSAlgorithm.HS256);
    }

    /** Todo correcto salvo la clave de firma: lo que fabricaria alguien que no conoce el secreto. */
    public String signedWithOtherKey() {
        byte[] other = "otra-clave-que-no-es-la-del-servicio-0123456789".getBytes(StandardCharsets.UTF_8);
        return build(issuer, List.of(audience), SERVICE, WorkloadScopes.WRITE, Instant.now().plusSeconds(120),
                other, JWSAlgorithm.HS256);
    }

    /** Algoritmo distinto del acordado: el servicio solo acepta HS256. */
    public String signedWithHs384() {
        byte[] longKey = new byte[secret.length * 2];
        System.arraycopy(secret, 0, longKey, 0, secret.length);
        System.arraycopy(secret, 0, longKey, secret.length, secret.length);
        return build(issuer, List.of(audience), SERVICE, WorkloadScopes.WRITE, Instant.now().plusSeconds(120),
                longKey, JWSAlgorithm.HS384);
    }

    /** El clasico {@code alg=none}: un token sin firma que dice ser valido. */
    public String unsigned() {
        return new PlainJWT(claims(issuer, List.of(audience), SERVICE, WorkloadScopes.WRITE,
                Instant.now().plusSeconds(120))).serialize();
    }

    public String malformed() {
        return "esto.no-es.un-jwt";
    }

    // ---- para MockMvc -----------------------------------------------------------------------------

    public RequestPostProcessor asWriter() {
        return bearer(writer());
    }

    public RequestPostProcessor asReader() {
        return bearer(reader());
    }

    public static RequestPostProcessor bearer(String token) {
        return request -> {
            request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + token);
            return request;
        };
    }

    // ---- internos -----------------------------------------------------------------------------------

    private static String build(String issuer, List<String> audience, String subject, String scope,
                                Instant expiration, byte[] key, JWSAlgorithm algorithm) {
        try {
            SignedJWT jwt = new SignedJWT(new JWSHeader(algorithm), claims(issuer, audience, subject, scope, expiration));
            jwt.sign(new MACSigner(key));
            return jwt.serialize();
        } catch (JOSEException e) {
            throw new IllegalStateException("No se pudo firmar el token de prueba", e);
        }
    }

    /** Los parametros en null omiten ese claim. */
    private static JWTClaimsSet claims(String issuer, List<String> audience, String subject, String scope,
                                       Instant expiration) {
        JWTClaimsSet.Builder claims = new JWTClaimsSet.Builder()
                .jwtID(UUID.randomUUID().toString())
                .claim("scope", scope)
                .issueTime(Date.from(expiration != null ? expiration.minusSeconds(120) : Instant.now()));
        if (issuer != null) {
            claims.issuer(issuer);
        }
        if (audience != null) {
            claims.audience(audience);
        }
        if (subject != null) {
            claims.subject(subject);
        }
        if (expiration != null) {
            claims.expirationTime(Date.from(expiration));
        }
        return claims.build();
    }
}
