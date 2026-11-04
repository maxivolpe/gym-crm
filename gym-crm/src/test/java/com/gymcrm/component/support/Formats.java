package com.gymcrm.component.support;

/** Formatos que varios pasos verifican (un solo lugar para que no se repitan las expresiones regulares). */
public final class Formats {

    /** Un JWT: tres tramos en base64url separados por puntos (cabecera.cuerpo.firma). */
    public static final String JWT = "[\\w-]+\\.[\\w-]+\\.[\\w-]+";

    private Formats() {
    }
}
