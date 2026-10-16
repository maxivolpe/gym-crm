package com.gymcrm.workload.security;

/**
 * Permisos (scopes) que puede traer un token de servicio. Un scope es un permiso concreto, no un
 * rol: gym-crm solo necesita avisar horas, asi que su token lleva unicamente {@code workload:write}
 * y no podria leer el resumen de nadie (principio de minimo privilegio).
 *
 * <p>Spring Security convierte cada scope del claim {@code scope} en una autoridad con el prefijo
 * {@code SCOPE_}; por eso existen las dos formas.</p>
 */
public final class WorkloadScopes {

    /** Registrar avisos: {@code POST /api/trainer-workloads}. */
    public static final String WRITE = "workload:write";
    /** Consultar horas: los {@code GET /api/trainer-workloads/...}. */
    public static final String READ = "workload:read";

    public static final String WRITE_AUTHORITY = "SCOPE_" + WRITE;
    public static final String READ_AUTHORITY = "SCOPE_" + READ;

    private WorkloadScopes() {
    }
}
