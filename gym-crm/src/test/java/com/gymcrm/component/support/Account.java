package com.gymcrm.component.support;

/**
 * Las credenciales que devolvio el alta de un perfil (o un login posterior), para que un escenario pueda actuar como
 * esa persona. Sabe de que tipo es porque cada tipo vive en un camino distinto de la API.
 */
public record Account(Role role, String username, String password, String token) {

    /** {@code /api/trainees/<username>} o {@code /api/trainers/<username>}, segun el tipo. */
    public String profilePath() {
        return role.profilePath(username);
    }

    /** La misma persona con otro token: una segunda sesion, abierta con un nuevo login. */
    public Account withToken(String newToken) {
        return new Account(role, username, password, newToken);
    }

    @Override
    public String toString() {
        return "Account[role=" + role + ", username=" + username + ", password=****, token=****]";
    }
}
