package com.gymcrm.workload.security;

/**
 * Permisos (scopes) que puede traer un token de servicio. Un scope es un permiso concreto, no un rol. Hoy hay uno solo:
 * este servicio es de consulta (los avisos de gym-crm llegan por una cola de ActiveMQ, no por HTTP), asi que quien lo
 * llama solo necesita {@code workload:read}.
 *
 * <p>Spring Security convierte cada scope del claim {@code scope} en una autoridad con el prefijo
 * {@code SCOPE_}; por eso existen las dos formas.</p>
 */
public final class WorkloadScopes {

    /** Consultar horas: los {@code GET /api/trainer-workloads/...}. */
    public static final String READ = "workload:read";

    public static final String READ_AUTHORITY = "SCOPE_" + READ;

    private WorkloadScopes() {
    }
}
