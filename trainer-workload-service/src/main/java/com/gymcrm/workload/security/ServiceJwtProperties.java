package com.gymcrm.workload.security;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Configuracion de los tokens de servicio ({@code gymcrm.workload.security.jwt.*}).
 *
 * @param secret   clave HMAC (HS256) con la que se firman y este servicio verifica los tokens: texto de al menos
 *                 32 caracteres que sale de la variable de entorno {@code SERVICE_JWT_SECRET}. Quien fabrica
 *                 tokens para consultar (scripts/service-token.sh) tiene que usar la misma.
 * @param issuer   quien debe haber emitido el token (claim {@code iss})
 * @param audience a quien debe estar dirigido el token (claim {@code aud}): un token valido pero emitido
 *                 para otro destinatario se rechaza, asi no sirve contra este servicio
 */
@ConfigurationProperties(prefix = "gymcrm.workload.security.jwt")
public record ServiceJwtProperties(
        String secret,
        @DefaultValue("gym-crm") String issuer,
        @DefaultValue("trainer-workload-service") String audience) {

    /** El toString() de un record imprimiria el secreto: quien lo tiene puede fabricar tokens. */
    @Override
    public String toString() {
        return "ServiceJwtProperties[secret=****, issuer=" + issuer + ", audience=" + audience + "]";
    }
}
