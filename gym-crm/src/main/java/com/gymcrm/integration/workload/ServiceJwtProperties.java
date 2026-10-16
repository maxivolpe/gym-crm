package com.gymcrm.integration.workload;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * Configuracion del token con el que gym-crm se identifica ante trainer-workload-service
 * ({@code gymcrm.integration.workload.jwt.*}). Es distinto del JWT de los usuarios
 * ({@code gymcrm.security.jwt.*}): otro secreto, otro destinatario y otros permisos.
 *
 * @param secret   clave HMAC (HS256) compartida con trainer-workload-service: texto de al menos 32
 *                 caracteres que sale de la variable de entorno {@code SERVICE_JWT_SECRET}. Tiene que
 *                 ser identica en los dos servicios.
 * @param issuer   quien emite el token (claim {@code iss}) y, como el servicio se identifica a si mismo,
 *                 tambien el claim {@code sub}
 * @param audience a quien va dirigido (claim {@code aud}): el microservicio rechaza cualquier token que
 *                 no lo nombre
 * @param ttl      vigencia del token. Corta a proposito: se emite uno nuevo por cada llamada, asi que si
 *                 alguien lo intercepta solo le sirve unos minutos
 */
@ConfigurationProperties(prefix = "gymcrm.integration.workload.jwt")
public record ServiceJwtProperties(
        String secret,
        @DefaultValue("gym-crm") String issuer,
        @DefaultValue("trainer-workload-service") String audience,
        @DefaultValue("2m") Duration ttl) {

    /** El toString() de un record imprimiria el secreto: quien lo tiene puede fabricar tokens. */
    @Override
    public String toString() {
        return "ServiceJwtProperties[secret=****, issuer=" + issuer + ", audience=" + audience + ", ttl=" + ttl + "]";
    }
}
