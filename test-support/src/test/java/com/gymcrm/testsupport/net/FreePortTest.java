package com.gymcrm.testsupport.net;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.ServerSocket;
import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class FreePortTest {

    private static final int FIRST_EPHEMERAL_PORT_ON_LINUX = 32_768;

    @Test
    @DisplayName("Devuelve un puerto por debajo del rango de las conexiones salientes de Windows y de Linux")
    void staysBelowTheEphemeralRange() {
        for (int i = 0; i < 50; i++) {
            assertThat(FreePort.next()).isBetween(20_000, FIRST_EPHEMERAL_PORT_ON_LINUX - 1);
        }
    }

    @Test
    @DisplayName("El puerto devuelto se puede abrir de verdad")
    void theReturnedPortCanBeOpened() throws IOException {
        int port = FreePort.next();

        try (ServerSocket socket = new ServerSocket(port)) {
            assertThat(socket.getLocalPort()).isEqualTo(port);
        }
    }

    @Test
    @DisplayName("Dos pedidos seguidos nunca devuelven el mismo puerto, aunque el primero todavia no se haya abierto")
    void neverHandsOutTheSamePortTwice() {
        Set<Integer> ports = new HashSet<>();

        for (int i = 0; i < 200; i++) {
            assertThat(ports.add(FreePort.next())).as("puerto repetido").isTrue();
        }
    }

    @Test
    @DisplayName("Un puerto que otro programa esta escuchando no esta libre; al soltarlo, si")
    void aPortInUseIsNotFree() throws IOException {
        int port = FreePort.next();

        try (ServerSocket taken = new ServerSocket(port)) {
            assertThat(FreePort.isFree(taken.getLocalPort())).isFalse();
        }
        assertThat(FreePort.isFree(port)).isTrue();
    }
}
