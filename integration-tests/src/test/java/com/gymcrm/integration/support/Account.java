package com.gymcrm.integration.support;

/**
 * Una persona registrada en gym-crm durante el escenario: lo que la API devolvio al darla de alta (username, password
 * generado y token) mas el nombre con que el feature la nombra. El username real lleva el sufijo propio del escenario.
 */
public record Account(String alias, String firstName, String lastName, String username, String password, String token) {

    /** Sin password ni token: una cuenta que termina en el mensaje de un fallo no tiene que filtrarlos al reporte. */
    @Override
    public String toString() {
        return "Account[alias=" + alias + ", username=" + username + ", password=****, token=****]";
    }
}
