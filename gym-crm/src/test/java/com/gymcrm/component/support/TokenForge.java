package com.gymcrm.component.support;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;

/**
 * Fabrica tokens falsos para probar que gym-crm rechaza cada uno. Todos traen el emisor correcto y un vencimiento
 * futuro: cada uno tiene UN solo defecto (la firma), asi un 401 solo puede deberse a ese defecto.
 */
public final class TokenForge {

    private static final String ISSUER = "gym-crm";
    private static final String OTHER_KEY = "una-clave-ajena-de-mas-de-32-bytes-0123456789";

    private TokenForge() {
    }

    /** Todo correcto salvo la clave de firma: lo que fabricaria alguien que no conoce el secreto de gym-crm. */
    public static String signedWithOtherKey(String username, Instant validUntil) {
        return Jwts.builder().subject(username).issuer(ISSUER).id("forged")
                .expiration(Date.from(validUntil))
                .signWith(Keys.hmacShaKeyFor(OTHER_KEY.getBytes(StandardCharsets.UTF_8)))
                .compact();
    }

    /** El clasico {@code alg=none}: un token sin firma que dice ser valido. */
    public static String unsigned(String username, Instant validUntil) {
        return Jwts.builder().subject(username).issuer(ISSUER).id("forged")
                .expiration(Date.from(validUntil)).compact();
    }

    /** Un token verdadero al que se le cambio la firma: el contenido ya no coincide con lo que se firmo. */
    public static String withTamperedSignature(String genuineToken) {
        String[] parts = genuineToken.split("\\.");
        return parts[0] + "." + parts[1] + ".firmaFalsa";
    }
}
