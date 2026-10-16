package com.gymcrm.integration.workload;

/** Que le paso a un training desde el punto de vista del microservicio: se agrego o se borro. */
public enum WorkloadAction {
    ADD,
    DELETE;

    /** La accion que deshace a esta: sirve para compensar un aviso ya entregado. */
    public WorkloadAction inverse() {
        return this == ADD ? DELETE : ADD;
    }
}
