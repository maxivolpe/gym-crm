package com.gymcrm.testsupport.net;

import java.io.IOException;
import java.net.ServerSocket;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Elige puertos libres para los servidores de prueba, FUERA del rango que el sistema operativo usa para las conexiones
 * salientes.
 *
 * <p><b>Por que no {@code new ServerSocket(0)}.</b> Ese puerto "libre" sale del rango efimero (en Windows desde el 49152,
 * en Linux desde el 32768), el mismo del que cada conexion saliente toma su puerto de origen. Cuando un test apaga un
 * servidor para probar una caida y lo vuelve a encender en el MISMO puerto, durante la caida cualquier conexion saliente
 * (a la base, al broker, un cliente HTTP) puede haberse quedado con ese numero: el servidor ya no puede reabrirlo y el
 * test falla por algo que no tiene que ver con lo que probaba. Los puertos de aca abajo no se asignan a ninguna
 * conexion saliente, asi que quedan libres para volver a usarlos.</p>
 */
public final class FreePort {

    // Por debajo de los dos rangos efimeros por defecto (Windows 49152+, Linux 32768+) y por encima de los puertos de servicios.
    private static final int FIRST = 20_000;
    private static final int LAST_EXCLUSIVE = 30_000;
    private static final int ATTEMPTS = 200;

    // Dos pedidos seguidos no pueden devolver el mismo puerto aunque el primero todavia no se haya abierto.
    private static final Set<Integer> HANDED_OUT = new HashSet<>();

    private FreePort() {
    }

    /** Un puerto que nadie esta escuchando ahora y que no se le dio a otro servidor de esta corrida. */
    public static synchronized int next() {
        for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
            int candidate = ThreadLocalRandom.current().nextInt(FIRST, LAST_EXCLUSIVE);
            if (!HANDED_OUT.contains(candidate) && isFree(candidate)) {
                HANDED_OUT.add(candidate);
                return candidate;
            }
        }
        throw new IllegalStateException("No hay un puerto libre entre " + FIRST + " y " + (LAST_EXCLUSIVE - 1));
    }

    /** {@code true} si nadie escucha en ese puerto ahora (visible para el test de esta clase). */
    static boolean isFree(int port) {
        try (ServerSocket socket = new ServerSocket(port)) {
            return socket.getLocalPort() == port;
        } catch (IOException inUse) {
            return false;
        }
    }
}
