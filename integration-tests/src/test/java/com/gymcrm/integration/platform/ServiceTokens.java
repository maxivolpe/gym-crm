package com.gymcrm.integration.platform;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;

/**
 * Fabrica los JWT de SERVICIO con los que se consulta a trainer-workload-service (lo mismo que hace
 * {@code scripts/service-token.sh}): HS256 firmado con el secreto compartido. Desde que gym-crm le avisa por la cola ya
 * ningun servicio los emite, asi que son los tests (y quien opera la plataforma) quienes los fabrican. Cada defecto posible
 * de un token tiene su metodo, con UN solo defecto a la vez: si el servicio lo acepta, se sabe que validacion falto.
 */
public final class ServiceTokens {

    private static final String ISSUER = "gym-crm";
    private static final String AUDIENCE = "trainer-workload-service";
    private static final String READ_SCOPE = "workload:read";
    private static final Duration VALIDITY = Duration.ofMinutes(30);
    private static final Base64.Encoder BASE64URL = Base64.getUrlEncoder().withoutPadding();

    private final String secret;

    public ServiceTokens(String secret) {
        this.secret = secret;
    }

    /** El token de quien consulta: valido, con el scope {@code workload:read}. */
    public String reader() {
        return mint(secret, ISSUER, AUDIENCE, READ_SCOPE, VALIDITY);
    }

    /** Genuino pero con otro scope: el servicio lo reconoce y no lo deja pasar (403). */
    public String withScope(String scope) {
        return mint(secret, ISSUER, AUDIENCE, scope, VALIDITY);
    }

    public String expired() {
        return mint(secret, ISSUER, AUDIENCE, READ_SCOPE, VALIDITY.negated());
    }

    /** Firmado con un secreto que no es el de la plataforma. */
    public String signedWithAnotherKey() {
        return mint("otro-secreto-totalmente-distinto-0123456789-abcdefghij", ISSUER, AUDIENCE, READ_SCOPE, VALIDITY);
    }

    /** Dirigido a otro servicio ({@code aud} distinto). */
    public String forAnotherService() {
        return mint(secret, ISSUER, "otro-servicio", READ_SCOPE, VALIDITY);
    }

    private static String mint(String key, String issuer, String audience, String scope, Duration validity) {
        long now = Instant.now().getEpochSecond();
        String header = encode("{\"alg\":\"HS256\",\"typ\":\"JWT\"}");
        String payload = encode("{\"iss\":\"" + issuer + "\",\"sub\":\"integration-tests\",\"aud\":\"" + audience
                + "\",\"scope\":\"" + scope + "\",\"iat\":" + now + ",\"exp\":" + (now + validity.toSeconds()) + "}");
        return header + "." + payload + "." + sign(key, header + "." + payload);
    }

    private static String sign(String key, String content) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return BASE64URL.encodeToString(mac.doFinal(content.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("No se pudo firmar el token de prueba", e);
        }
    }

    private static String encode(String json) {
        return BASE64URL.encodeToString(json.getBytes(StandardCharsets.UTF_8));
    }
}
