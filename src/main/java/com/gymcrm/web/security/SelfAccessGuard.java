package com.gymcrm.web.security;

import com.gymcrm.exception.AccessDeniedException;

/**
 * Confirma que las credenciales autenticadas correspondan al username objetivo de la operacion
 * (este es un modelo self-service: cada quien administra su propio perfil). Metodo estatico, sin
 * estado ni dependencias, mismo criterio que {@link com.gymcrm.util.Validations}.
 */
public final class SelfAccessGuard {

    private SelfAccessGuard() {
    }

    public static void requireSelf(Credentials credentials, String targetUsername) {
        if (!credentials.username().equals(targetUsername)) {
            throw new AccessDeniedException(
                    "El usuario autenticado no puede operar sobre el perfil de '" + targetUsername + "'");
        }
    }
}
