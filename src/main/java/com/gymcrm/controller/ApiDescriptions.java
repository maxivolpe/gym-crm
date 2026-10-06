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

    private ApiDescriptions() {
    }
}
