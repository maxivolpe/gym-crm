package com.gymcrm.testsupport.http;

import com.jayway.jsonpath.JsonPath;

import java.net.http.HttpHeaders;
import java.util.Optional;

/**
 * Lo que respondio un servicio: status, cabeceras y cuerpo, tal cual. El cliente NO lanza excepciones por un 4xx o un
 * 5xx: en un test de API el error es un resultado esperado, y es el escenario quien decide si estuvo bien.
 */
public record ApiResponse(int status, HttpHeaders headers, String body) {

    /** Valor de una cabecera (sin distinguir mayusculas), si vino. */
    public Optional<String> header(String name) {
        return headers.firstValue(name);
    }

    /** Lee un campo del cuerpo JSON con una expresion JsonPath ({@code $.username}). Falla si no existe. */
    public <T> T json(String path) {
        return JsonPath.read(body, path);
    }

    /** {@code true} si el cuerpo es JSON y tiene ese campo. */
    public boolean hasJson(String path) {
        try {
            JsonPath.read(body, path);
            return true;
        } catch (RuntimeException e) {
            // Sin ese campo, JSON mal formado o cuerpo vacio: en los tres casos "no lo tiene".
            return false;
        }
    }

    @Override
    public String toString() {
        return "ApiResponse[status=" + status + ", body=" + body + "]";
    }
}
