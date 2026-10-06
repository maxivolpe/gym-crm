package com.gymcrm.security.bruteforce;

import java.time.Instant;
import java.util.Optional;

/**
 * Protector de fuerza bruta: cuenta los logins por username y bloquea al que llega al limite
 * (3 intentos fallidos -> 5 minutos, configurable). Se lleva la cuenta por el username que se
 * INTENTO, exista o no: si solo bloqueara cuentas reales, que un username quede bloqueado (o no) le
 * diria a un atacante cuales existen.
 *
 * <p><b>El intento se cuenta ANTES de verificar el password</b> y el acierto lo borra
 * ({@link #recordSuccess}), en vez de contar el fallo despues de verificar. Verificar un password
 * (BCrypt) tarda decenas de milisegundos: con "chequear, verificar, contar el fallo", todos los
 * requests simultaneos pasarian el chequeo antes de que el primero registre algo y el limite de 3 se
 * podria esquivar probando N passwords en paralelo. Contando primero, y de forma atomica junto con el
 * chequeo, solo los primeros 3 llegan a verificar.</p>
 */
public interface LoginAttemptService {

    /**
     * Operacion atomica: si {@code username} esta bloqueado devuelve hasta cuando y NO cuenta nada; si
     * no, cuenta este intento (como fallido hasta que se pruebe lo contrario) y devuelve vacio, lo que
     * autoriza a verificar el password. Al llegar al limite, este mismo intento deja bloqueado al username.
     */
    Optional<Instant> beginAttempt(String username);

    /** Hasta cuando esta bloqueado {@code username}; vacio si puede intentar loguearse. Solo lectura. */
    Optional<Instant> blockedUntil(String username);

    /** Un login exitoso borra el historial de intentos del username (y con el, un bloqueo que su propio intento haya disparado). */
    void recordSuccess(String username);
}
