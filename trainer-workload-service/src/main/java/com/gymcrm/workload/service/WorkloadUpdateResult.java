package com.gymcrm.workload.service;

/** Que paso con un aviso al procesarlo: lo que el servicio le cuenta al llamador (y deja en el log). */
public enum WorkloadUpdateResult {

    /** El aviso se aplico: se sumo o se resto la duracion y se guardo el documento del trainer. */
    APPLIED,

    /** Ese mismo mensaje ya se habia aplicado (el broker lo entrego de nuevo): no se toco nada. */
    DUPLICATE,

    /** Un DELETE de un trainer del que nunca hubo un aviso: no hay nada que restar, no se crea nada. */
    IGNORED
}
