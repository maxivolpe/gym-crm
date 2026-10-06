package com.gymcrm.support;

import com.gymcrm.security.AuthenticatedUser;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.Instant;

/** Atajo para los tests de controller: simula un request ya autenticado por el filtro JWT como {@code username}. */
public final class TestAuth {

    private TestAuth() {
    }

    public static RequestPostProcessor asUser(String username) {
        AuthenticatedUser principal = new AuthenticatedUser(username, "test-jti-" + username,
                Instant.parse("2099-01-01T00:00:00Z"));
        return SecurityMockMvcRequestPostProcessors.authentication(
                UsernamePasswordAuthenticationToken.authenticated(principal, null,
                        AuthorityUtils.createAuthorityList("ROLE_USER")));
    }
}
