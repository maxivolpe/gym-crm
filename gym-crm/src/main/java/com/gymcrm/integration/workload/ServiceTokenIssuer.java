package com.gymcrm.integration.workload;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.UUID;

/**
 * Emite los tokens con los que gym-crm se autentica ante trainer-workload-service (Task_Microservices,
 * punto 7: Bearer token JWT para la integracion entre microservicios).
 *
 * <p><b>No reenvia el token del usuario.</b> Ese token pertenece a un trainee o trainer, no tiene permisos
 * sobre el microservicio, y en operaciones como el borrado en cascada de un trainee ni siquiera hay un
 * usuario cuyo token reutilizar. gym-crm firma uno PROPIO que dice quien llama ({@code sub}), a quien va
 * dirigido ({@code aud}) y que puede hacer ({@code scope}), con vigencia corta. Se emite uno por llamada:
 * firmar con HMAC cuesta microsegundos y evita guardar estado.</p>
 *
 * <p>Se crea solo si {@code gymcrm.integration.workload.enabled} es true (el valor por defecto); con
 * {@code false} gym-crm corre solo, sin microservicio y sin necesitar el secreto.</p>
 */
@Service
@ConditionalOnProperty(prefix = "gymcrm.integration.workload", name = "enabled", havingValue = "true",
        matchIfMissing = true)
public class ServiceTokenIssuer {

    static final int MIN_SECRET_BYTES = 32;
    /** Permiso para registrar avisos en el microservicio (lo unico que gym-crm necesita hacer). */
    public static final String SCOPE_WORKLOAD_WRITE = "workload:write";

    private static final Logger log = LoggerFactory.getLogger(ServiceTokenIssuer.class);

    private final ServiceJwtProperties properties;
    private final Clock clock;
    private final SecretKey key;

    public ServiceTokenIssuer(ServiceJwtProperties properties, Clock clock) {
        if (properties.ttl() == null || properties.ttl().isZero() || properties.ttl().isNegative()) {
            throw new IllegalStateException("gymcrm.integration.workload.jwt.ttl debe ser una duracion positiva");
        }
        this.properties = properties;
        this.clock = clock;
        this.key = signingKey(properties.secret());
    }

    /**
     * Firma un token nuevo con los scopes indicados.
     *
     * @throws IllegalArgumentException si no se pide ningun scope: un token sin permisos no sirve
     */
    public String issue(String... scopes) {
        if (scopes == null || scopes.length == 0) {
            throw new IllegalArgumentException("Un token de servicio necesita al menos un scope");
        }
        // El JWT guarda las fechas en segundos: se trunca para que iat y exp sean exactamente los del token.
        Instant issuedAt = clock.instant().truncatedTo(ChronoUnit.SECONDS);
        String tokenId = UUID.randomUUID().toString();
        String token = Jwts.builder()
                .id(tokenId)
                .issuer(properties.issuer())
                .subject(properties.issuer())
                .audience().add(properties.audience()).and()
                .claim("scope", String.join(" ", scopes))
                .issuedAt(Date.from(issuedAt))
                .expiration(Date.from(issuedAt.plus(properties.ttl())))
                .signWith(key, Jwts.SIG.HS256)
                .compact();
        // Se loguea el id, nunca el token: quien lo lea del log podria usarlo mientras no venza.
        log.debug("Token de servicio emitido: jti={}, scopes={}, vigencia={}", tokenId, String.join(" ", scopes),
                properties.ttl());
        return token;
    }

    /** Falla al arrancar, con un mensaje que nombra la variable pero nunca un valor. */
    private static SecretKey signingKey(String secret) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("Falta el secreto de los tokens de servicio: definir la variable de "
                    + "entorno SERVICE_JWT_SECRET (gymcrm.integration.workload.jwt.secret), de al menos "
                    + MIN_SECRET_BYTES + " caracteres, igual al de trainer-workload-service. Para correr gym-crm "
                    + "sin el microservicio: gymcrm.integration.workload.enabled=false");
        }
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < MIN_SECRET_BYTES) {
            throw new IllegalStateException("gymcrm.integration.workload.jwt.secret es demasiado corto: HS256 "
                    + "exige al menos " + MIN_SECRET_BYTES + " bytes (se recomienda generarlo con "
                    + "`openssl rand -base64 48`)");
        }
        return Keys.hmacShaKeyFor(bytes);
    }
}
