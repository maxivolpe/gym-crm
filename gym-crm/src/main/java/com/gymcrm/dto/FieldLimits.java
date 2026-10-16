package com.gymcrm.dto;

/**
 * Largos maximos de los textos que llegan por la API. Existen para rechazar con un 400 claro, ANTES de llegar a
 * la base, lo que la base rechazaria con un error interno: las columnas de texto miden 255, y un valor mas largo
 * (un nombre de 50.000 caracteres, por ejemplo) saldria como un 500.
 */
public final class FieldLimits {

    /**
     * Nombre y apellido. El username se arma como {@code Nombre.Apellido} (mas un sufijo numerico si ya existe),
     * asi que con 100 + 1 + 100 + sufijo queda siempre por debajo de los 255 de la columna.
     */
    public static final int NAME_MAX = 100;

    /** Texto libre (direccion, nombre de un training): el largo de la columna. */
    public static final int TEXT_MAX = 255;

    private FieldLimits() {
    }
}
