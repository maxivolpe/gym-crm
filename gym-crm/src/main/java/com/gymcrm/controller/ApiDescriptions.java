package com.gymcrm.controller;

/**
 * Descripciones de los codigos HTTP que documentan los {@code @ApiResponse} de los controllers
 * (Nota 19). Constantes para no repetir el mismo literal en cada endpoint; cada endpoint declara
 * SOLO los codigos que realmente puede devolver.
 */
final class ApiDescriptions {

    static final String OK = "Operacion exitosa";
    static final String CREATED = "Perfil creado: el body trae las credenciales generadas y un token Bearer, y Location apunta al perfil";
    static final String BAD_REQUEST = "Request invalido: falta un campo obligatorio o tiene un formato incorrecto";
    static final String UNAUTHORIZED = "Falta el token Bearer o es invalido, expirado o fue revocado por un logout";
    static final String FORBIDDEN = "El usuario autenticado no puede operar sobre el perfil indicado";
    static final String NOT_FOUND = "El recurso indicado no existe";
    static final String CONFLICT = "El perfil ya esta en el estado pedido (activar/desactivar no es idempotente)";
    static final String TOO_MANY_REQUESTS = "Usuario bloqueado por demasiados intentos fallidos: la cabecera Retry-After indica los segundos de espera";

    // Operaciones que avisan a trainer-workload-service (agregar un training, borrar un trainee): si el aviso
    // no se confirma, la operacion se revierte entera.
    static final String WORKLOAD_REJECTED = "trainer-workload-service rechazo el aviso (token o aviso invalido, o fallo interno de el): la operacion se revirtio";
    static final String WORKLOAD_UNAVAILABLE = "trainer-workload-service no esta disponible (caido, sin instancias en Eureka o con el circuit breaker abierto): la operacion se revirtio";
    static final String WORKLOAD_TIMEOUT = "trainer-workload-service no respondio a tiempo: la operacion se revirtio";

    private ApiDescriptions() {
    }
}
