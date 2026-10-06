package com.gymcrm.security.jwt;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * Configuracion de los JWT ({@code gymcrm.security.jwt.*}).
 *
 * @param secret     clave HMAC con la que se firman y verifican los tokens (HS256): texto de al menos
 *                   32 caracteres. En dev/stg/prod sale SIEMPRE de la variable de entorno
 *                   {@code JWT_SECRET} y es obligatoria; en el perfil local puede omitirse y la app
 *                   genera una clave efimera (ver {@link JwtConfig}).
 * @param expiration vigencia de un token desde que se emite
 * @param issuer     valor del claim {@code iss}; al validar se exige que coincida
 */
@ConfigurationProperties(prefix = "gymcrm.security.jwt")
public record JwtProperties(
        String secret,
        @DefaultValue("30m") Duration expiration,
        @DefaultValue("gym-crm") String issuer) {

    /** El toString() de un record imprimiria el secreto de firma: quien lo tiene puede fabricar tokens. */
    @Override
    public String toString() {
        return "JwtProperties[secret=****, expiration=" + expiration + ", issuer=" + issuer + "]";
    }
}
