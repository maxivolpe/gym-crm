package com.gymcrm.security;

import com.gymcrm.security.jwt.RevokedTokenStore;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.logout.LogoutHandler;

/**
 * La parte con efecto del logout: revoca el token con el que se hizo el request. Spring Security
 * la invoca desde su {@code LogoutFilter}, que es como queda "configurado el logout en Spring
 * Security" (ver {@code SecurityConfig}).
 *
 * <p>Si el request no trae un token valido ({@code authentication} es null) no hay nada que
 * revocar: el cierre de sesion de {@link BearerLogoutSuccessHandler} contesta 401 en ese caso.</p>
 */
public class RevokeTokenLogoutHandler implements LogoutHandler {

    private static final Logger log = LoggerFactory.getLogger(RevokeTokenLogoutHandler.class);

    private final RevokedTokenStore revokedTokenStore;

    public RevokeTokenLogoutHandler(RevokedTokenStore revokedTokenStore) {
        this.revokedTokenStore = revokedTokenStore;
    }

    @Override
    public void logout(HttpServletRequest request, HttpServletResponse response, Authentication authentication) {
        if (authentication != null && authentication.getPrincipal() instanceof AuthenticatedUser user) {
            revokedTokenStore.revoke(user.tokenId(), user.expiresAt());
            log.info("Logout: token revocado para username={}", user.username());
        }
    }
}
