package com.gymcrm.security.jwt;

/**
 * El token JWT presentado no se puede aceptar. Lleva el motivo (para el log del servidor); al
 * cliente siempre se le responde el mismo 401 generico, para no darle pistas a quien prueba tokens.
 * El mensaje nunca incluye el token.
 */
public class InvalidTokenException extends RuntimeException {

    /** Por que se rechazo. */
    public enum Reason {
        /** Paso su fecha de expiracion. */
        EXPIRED,
        /** Firma incorrecta, formato roto, algoritmo, emisor o claims obligatorios invalidos. */
        INVALID,
        /** Es un token valido pero su dueno hizo logout. */
        REVOKED
    }

    private final Reason reason;

    public InvalidTokenException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public InvalidTokenException(Reason reason, String message, Throwable cause) {
        super(message, cause);
        this.reason = reason;
    }

    public Reason getReason() {
        return reason;
    }
}
