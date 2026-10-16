package com.gymcrm.security;

import com.gymcrm.exception.AccessDeniedException;

/**
 * Confirma que el usuario autenticado (el del token) sea el dueno del recurso que pide (este es un
 * modelo self-service: cada quien administra su propio perfil). Metodo estatico, sin estado ni
 * dependencias, mismo criterio que {@link com.gymcrm.util.Validations}.
 */
public final class SelfAccessGuard {

    private SelfAccessGuard() {
    }

    public static void requireSelf(AuthenticatedUser caller, String targetUsername) {
        if (!caller.username().equals(targetUsername)) {
            throw new AccessDeniedException(
                    "El usuario autenticado no puede operar sobre el perfil de '" + targetUsername + "'");
        }
    }
}
