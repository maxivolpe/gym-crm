package com.gymcrm.broker;

import org.apache.activemq.broker.BrokerService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

class BrokerKeepAliveTest {

    @Test
    @DisplayName("run vuelve enseguida y deja un hilo NO daemon esperando a que el broker se detenga")
    void run_dejaUnHiloEsperandoYNoBloquea() throws Exception {
        BrokerService broker = mock(BrokerService.class);
        CountDownLatch waiting = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Thread[] waiter = new Thread[1];
        doAnswer(invocation -> {
            waiter[0] = Thread.currentThread();
            waiting.countDown();
            release.await(10, TimeUnit.SECONDS);
            return null;
        }).when(broker).waitUntilStopped();

        new BrokerKeepAlive(broker).run(null);   // si bloqueara, este test no llegaria a la linea siguiente

        assertThat(waiting.await(5, TimeUnit.SECONDS)).as("el hilo espera al broker").isTrue();
        assertThat(waiter[0].isDaemon()).as("no daemon: mantiene viva la JVM").isFalse();
        assertThat(waiter[0].getName()).isEqualTo("broker-keep-alive");
        release.countDown();
    }
}
