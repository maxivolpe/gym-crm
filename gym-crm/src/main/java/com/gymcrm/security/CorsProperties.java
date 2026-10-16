package com.gymcrm.security;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;
import java.util.List;

/**
 * Politica CORS ({@code gymcrm.security.cors.*}). Por defecto NO se permite ningun origen: un
 * navegador que cargue una pagina de otro sitio no puede llamar a la API hasta que el entorno lo
 * habilite listando sus origenes en {@code allowed-origins}. No se usan cookies (el token viaja en
 * la cabecera Authorization), asi que no se habilitan credenciales CORS.
 *
 * @param allowedOrigins  origenes exactos permitidos, p. ej. {@code https://app.example.com}
 * @param allowedMethods  metodos HTTP permitidos
 * @param allowedHeaders  cabeceras que el navegador puede enviar
 * @param exposedHeaders  cabeceras de la respuesta que el JavaScript de la pagina puede leer
 * @param maxAge          cuanto puede cachear el navegador la respuesta al preflight
 */
@ConfigurationProperties(prefix = "gymcrm.security.cors")
public record CorsProperties(
        @DefaultValue List<String> allowedOrigins,
        @DefaultValue({"GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"}) List<String> allowedMethods,
        @DefaultValue({"Authorization", "Content-Type", "Accept"}) List<String> allowedHeaders,
        @DefaultValue({"X-Transaction-Id", "Retry-After", "Location", "WWW-Authenticate"}) List<String> exposedHeaders,
        @DefaultValue("1h") Duration maxAge) {
}
