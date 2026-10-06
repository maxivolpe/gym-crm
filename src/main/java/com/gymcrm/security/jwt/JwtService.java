package com.gymcrm.security.jwt;

import com.gymcrm.security.AuthenticatedUser;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.JwtParser;
import io.jsonwebtoken.Jwts;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.UUID;

/**
 * Emite y valida los JWT (Bearer tokens). Es la unica clase que conoce el formato del token y la
 * libreria (jjwt): el resto de la aplicacion solo ve {@link IssuedToken} y {@link AuthenticatedUser}.
 *
 * <p>El token es un JWS firmado con HMAC-SHA256 y lleva los claims {@code iss}, {@code sub}
 * (username), {@code jti} (id unico, es lo que permite revocarlo en el logout), {@code iat} y
 * {@code exp}. NO lleva ningun dato sensible: el payload de un JWT va en Base64, no cifrado.</p>
 *
 * <p>Al validar se exige firma correcta, algoritmo HS256 (se rechaza {@code alg=none} y cualquier
 * otro), emisor esperado, no vencido y presencia de {@code sub}, {@code jti} y {@code exp}: sin
 * {@code exp} un token viviria para siempre. Recibe el {@link Clock} para que los tests controlen
 * el tiempo sin dormir.</p>
 */
@Service
public class JwtService {

    private static final String ALGORITHM = "HS256";

    private final SecretKey key;
    private final JwtProperties properties;
    private final Clock clock;
    private final JwtParser parser;

    public JwtService(SecretKey key, JwtProperties properties, Clock clock) {
        if (properties.expiration() == null || properties.expiration().isZero() || properties.expiration().isNegative()) {
            throw new IllegalArgumentException("gymcrm.security.jwt.expiration debe ser una duracion positiva");
        }
        if (properties.issuer() == null || properties.issuer().isBlank()) {
            throw new IllegalArgumentException("gymcrm.security.jwt.issuer no puede estar vacio");
        }
        this.key = key;
        this.properties = properties;
        this.clock = clock;
        this.parser = Jwts.parser()
                .verifyWith(key)
                .requireIssuer(properties.issuer())
                .clock(() -> Date.from(clock.instant()))
                .build();
    }

    /** Firma un token nuevo para {@code username}, valido por {@code gymcrm.security.jwt.expiration}. */
    public IssuedToken issue(String username) {
        // El JWT guarda fechas en segundos: se trunca aca para que issuedAt/expiresAt del
        // IssuedToken sean EXACTAMENTE los que despues se leen del token.
        Instant issuedAt = clock.instant().truncatedTo(ChronoUnit.SECONDS);
        Instant expiresAt = issuedAt.plus(properties.expiration());
        String token = Jwts.builder()
                .id(UUID.randomUUID().toString())
                .issuer(properties.issuer())
                .subject(username)
                .issuedAt(Date.from(issuedAt))
                .expiration(Date.from(expiresAt))
                .signWith(key, Jwts.SIG.HS256)
                .compact();
        return new IssuedToken(token, issuedAt, expiresAt);
    }

    /**
     * Verifica el token y devuelve la identidad que declara.
     *
     * @throws InvalidTokenException si esta vencido o no es un token nuestro, integro y completo.
     */
    public AuthenticatedUser parse(String token) {
        Jws<Claims> jws;
        try {
            jws = parser.parseSignedClaims(token);
        } catch (ExpiredJwtException e) {
            throw new InvalidTokenException(InvalidTokenException.Reason.EXPIRED, "Token expirado", e);
        } catch (JwtException | IllegalArgumentException e) {
            throw new InvalidTokenException(InvalidTokenException.Reason.INVALID, "Token invalido", e);
        }

        if (!ALGORITHM.equals(jws.getHeader().getAlgorithm())) {
            throw invalid("Algoritmo de firma no permitido");
        }
        Claims claims = jws.getPayload();
        String username = claims.getSubject();
        String tokenId = claims.getId();
        Date expiration = claims.getExpiration();
        if (username == null || username.isBlank() || tokenId == null || tokenId.isBlank() || expiration == null) {
            throw invalid("Faltan claims obligatorios (sub, jti, exp)");
        }
        return new AuthenticatedUser(username, tokenId, expiration.toInstant());
    }

    private static InvalidTokenException invalid(String message) {
        return new InvalidTokenException(InvalidTokenException.Reason.INVALID, message);
    }
}
