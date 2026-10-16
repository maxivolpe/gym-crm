package com.gymcrm.dto.auth;

import com.gymcrm.security.jwt.IssuedToken;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LoginResponseTest {

    private final IssuedToken issued = new IssuedToken("eyJ-token-secreto",
            Instant.parse("2026-01-15T10:00:00Z"), Instant.parse("2026-01-15T10:30:00Z"));

    @Test
    void from_copiaElTokenYLoDescribeComoBearerConSuVigencia() {
        LoginResponse response = LoginResponse.from(issued);

        assertEquals("eyJ-token-secreto", response.token());
        assertEquals("Bearer", response.tokenType());
        assertEquals(1800, response.expiresIn());
    }

    @Test
    void toString_nuncaIncluyeElToken() {
        String text = LoginResponse.from(issued).toString();

        assertFalse(text.contains("eyJ-token-secreto"));
        assertTrue(text.contains("Bearer"));
    }
}
