package com.gymcrm.security;

import com.gymcrm.security.bruteforce.LoginAttemptProperties;
import com.gymcrm.security.jwt.JwtProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Deja en el log, al terminar el arranque, con que politica de seguridad quedo corriendo la app:
 * vigencia de los tokens, regla de bloqueo y origenes CORS permitidos. Sirve para confirmar de un
 * vistazo, por ejemplo, que prod no quedo con origenes de desarrollo habilitados. Nunca imprime el
 * secreto de firma: solo los parametros de la politica.
 */
@Component
public class SecurityStartupLogger {

    private static final Logger log = LoggerFactory.getLogger(SecurityStartupLogger.class);

    private final JwtProperties jwtProperties;
    private final LoginAttemptProperties loginAttemptProperties;
    private final CorsProperties corsProperties;

    public SecurityStartupLogger(JwtProperties jwtProperties, LoginAttemptProperties loginAttemptProperties,
                                 CorsProperties corsProperties) {
        this.jwtProperties = jwtProperties;
        this.loginAttemptProperties = loginAttemptProperties;
        this.corsProperties = corsProperties;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void logSecurityPolicy() {
        log.info("Seguridad | JWT HS256 vence a los {} (emisor={}) | bloqueo: {} login(s) fallidos -> {} | CORS origenes={}",
                jwtProperties.expiration(), jwtProperties.issuer(),
                loginAttemptProperties.maxFailedAttempts(), loginAttemptProperties.lockDuration(),
                corsProperties.allowedOrigins().isEmpty() ? "(ninguno)" : corsProperties.allowedOrigins());
    }
}
