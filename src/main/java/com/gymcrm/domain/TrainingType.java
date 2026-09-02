package com.gymcrm.domain;

/**
 * Catalogo cerrado de disciplinas del gimnasio.
 * El enunciado la modela como una entidad aparte (con su propio storage), pero como solo tiene
 * un atributo (el nombre) y una lista de valores fija y conocida de antemano, un enum es la
 * representacion mas simple posible (KISS): no necesita DAO ni storage propio, y de paso es
 * imposible crear un "tipo de entrenamiento" invalido en tiempo de compilacion.
 */
public enum TrainingType {
    FITNESS,
    YOGA,
    ZUMBA,
    STRETCHING,
    RESISTANCE,
    CARDIO
}
