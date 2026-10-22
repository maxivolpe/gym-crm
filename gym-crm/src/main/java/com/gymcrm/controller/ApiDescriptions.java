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

    // Operaciones que publican un aviso para trainer-workload-service en el broker (agregar un training, borrar un
    // trainee): si el broker no confirma el aviso, la operacion se revierte entera.
    static final String WORKLOAD_REJECTED = "El broker de mensajeria rechazo el aviso (credenciales invalidas o aviso que no se pudo armar): la operacion se revirtio";
    static final String WORKLOAD_UNAVAILABLE = "El broker de mensajeria (ActiveMQ) no esta disponible: el aviso no se publico y la operacion se revirtio";
    static final String WORKLOAD_TIMEOUT = "El broker de mensajeria no confirmo el aviso a tiempo: la operacion se revirtio";

    private ApiDescriptions() {
    }
}
