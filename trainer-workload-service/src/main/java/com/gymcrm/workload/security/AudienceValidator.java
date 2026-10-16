package com.gymcrm.workload.security;

import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.List;

/**
 * Exige que el token este dirigido a ESTE servicio (claim {@code aud}). La firma y el emisor no
 * alcanzan: gym-crm firma con la misma tecnologia tokens de usuario y tokens para otros servicios, y
 * un token legitimo emitido para otro destinatario no tiene que servir aca. Un token sin {@code aud}
 * (p. ej. el de un usuario) tambien se rechaza.
 */
public class AudienceValidator implements OAuth2TokenValidator<Jwt> {

    private static final OAuth2Error WRONG_AUDIENCE = new OAuth2Error(OAuth2ErrorCodes.INVALID_TOKEN,
            "El token no esta dirigido a este servicio (claim aud)", null);

    private final String audience;

    public AudienceValidator(String audience) {
        this.audience = audience;
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt token) {
        List<String> audiences = token.getAudience();
        if (audiences != null && audiences.contains(audience)) {
            return OAuth2TokenValidatorResult.success();
        }
        return OAuth2TokenValidatorResult.failure(WRONG_AUDIENCE);
    }
}
