package com.gymcrm.security.jwt;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;

/**
 * Arma la clave con la que se firman los JWT a partir de {@code gymcrm.security.jwt.secret}.
 *
 * <ul>
 *   <li><b>Con secreto configurado</b> (dev/stg/prod, via {@code JWT_SECRET}): tiene que medir al
 *       menos 32 bytes, el minimo de HS256 (256 bits); una clave mas corta se rechaza al arrancar
 *       en vez de aceptar firmas facilmente adivinables.</li>
 *   <li><b>Sin secreto, solo en el perfil local</b>: se genera una clave aleatoria efimera. No hay
 *       ningun secreto en el repo que alguien pueda usar para fabricar tokens, y es coherente con
 *       local, cuya base H2 tambien muere al apagar la app (los tokens dejan de valer a la vez).</li>
 *   <li><b>Sin secreto en cualquier otro perfil</b>: la app no arranca. Una clave efimera ahi
 *       invalidaria todos los tokens en cada reinicio y los haria incompatibles entre instancias.</li>
 * </ul>
 */
@Configuration
public class JwtConfig {

    private static final Logger log = LoggerFactory.getLogger(JwtConfig.class);
    static final int MIN_SECRET_BYTES = 32;

    @Bean
    public SecretKey jwtSigningKey(JwtProperties properties, Environment environment) {
        String secret = properties.secret();
        if (secret == null || secret.isBlank()) {
            if (!environment.acceptsProfiles(Profiles.of("local"))) {
                throw new IllegalStateException("Falta el secreto de firma JWT: definir la variable de entorno "
                        + "JWT_SECRET (gymcrm.security.jwt.secret), de al menos " + MIN_SECRET_BYTES + " caracteres");
            }
            log.warn("gymcrm.security.jwt.secret no esta definido: se usa una clave de firma EFIMERA. Los tokens "
                    + "dejan de valer al reiniciar la app (valido solo para el perfil local)");
            return Jwts.SIG.HS256.key().build();
        }
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < MIN_SECRET_BYTES) {
            throw new IllegalStateException("gymcrm.security.jwt.secret es demasiado corto: HS256 exige al menos "
                    + MIN_SECRET_BYTES + " bytes (se recomienda generarlo con `openssl rand -base64 48`)");
        }
        return Keys.hmacShaKeyFor(bytes);
    }
}
