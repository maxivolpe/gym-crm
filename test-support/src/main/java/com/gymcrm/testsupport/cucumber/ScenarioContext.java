package com.gymcrm.testsupport.cucumber;

import com.gymcrm.testsupport.http.ApiClient;
import com.gymcrm.testsupport.http.ApiResponse;

/**
 * Lo que los pasos genericos ({@link HttpResponseSteps}) necesitan saber del escenario en curso: a quien le hablan y cual
 * fue la ultima respuesta. Cada modulo de test tiene su propio "mundo del escenario" (con sus usuarios, sus colas, sus
 * tokens) y lo implementa: asi los pasos que verifican status, cabeceras y JSON se escriben UNA vez para todos.
 */
public interface ScenarioContext {

    /** El cliente HTTP del servicio bajo prueba. */
    ApiClient http();

    /** Guarda la ultima respuesta del servicio, la que miran los pasos {@code Then}. */
    void respondedWith(ApiResponse latest);

    ApiResponse response();

    /** Anota un dato de la respuesta actual para compararlo despues con el de otra (un solo dato por escenario). */
    void note(String value);

    String note();

    /**
     * Reemplaza los {@code {Nombre}} de un camino o un cuerpo por el dato real que el mundo asigno a esa persona (por
     * ejemplo su username, que lleva el sufijo propio del escenario). Sin marcadores devuelve el texto igual.
     */
    String expand(String text);
}
