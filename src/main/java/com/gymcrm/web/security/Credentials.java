package com.gymcrm.web.security;

/**
 * Par username/password decodificado de la cabecera {@code Authorization: Basic ...} de un
 * request. Se resuelve como argumento de controller via {@link AuthPrincipal} +
 * {@link BasicAuthArgumentResolver} y se pasa tal cual a los metodos de servicio existentes, que
 * ya saben autenticar {@code (username, password)}.
 */
public record Credentials(String username, String password) {

    /**
     * El toString() que genera un record incluiria el password. Se enmascara, igual que
     * {@link com.gymcrm.domain.User#toString()}: es lo primero que termina en un log si alguien
     * escribe {@code log.info("{}", credentials)}.
     */
    @Override
    public String toString() {
        return "Credentials[username=" + username + ", password=****]";
    }
}
