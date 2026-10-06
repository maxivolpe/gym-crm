package com.gymcrm.dto.common;

import com.gymcrm.domain.User;
import com.gymcrm.security.jwt.IssuedToken;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RegistrationResponseTest {

    private final User user = new User("Ana", "Lopez", "Ana.Lopez", "$2a$10$hash-guardado-en-la-base", true);
    private final IssuedToken token = new IssuedToken("eyJ-token-secreto",
            Instant.parse("2026-01-15T10:00:00Z"), Instant.parse("2026-01-15T10:30:00Z"));

    @Test
    void of_devuelveElPasswordEnClaroGenerado_nuncaElHashDeLaEntidad() {
        RegistrationResponse response = RegistrationResponse.of(user, "aB3dE9fG1h", token);

        assertEquals("Ana.Lopez", response.username());
        assertEquals("aB3dE9fG1h", response.password());
        assertEquals("eyJ-token-secreto", response.token());
    }

    @Test
    void toString_nuncaIncluyePasswordNiToken() {
        String text = RegistrationResponse.of(user, "aB3dE9fG1h", token).toString();

        assertFalse(text.contains("aB3dE9fG1h"));
        assertFalse(text.contains("eyJ-token-secreto"));
        assertTrue(text.contains("Ana.Lopez"));
    }
}
