package com.gymcrm.workload.support;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/** Ayuda para los tests de concurrencia: lanza varias tareas en hilos distintos y las suelta TODAS a la vez. */
public final class Concurrently {

    private Concurrently() {
    }

    /**
     * Ejecuta cada tarea en su propio hilo, las arranca juntas (con una compuerta, para que choquen de verdad en vez de
     * correr una detras de otra) y espera a que terminen todas. Devuelve sus resultados en el orden de las tareas; si una
     * lanzo una excepcion, se relanza aca.
     */
    public static <T> List<T> runTogether(List<Callable<T>> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        CountDownLatch gate = new CountDownLatch(1);
        try {
            List<Future<T>> futures = new ArrayList<>();
            for (Callable<T> task : tasks) {
                futures.add(pool.submit(() -> {
                    gate.await();
                    return task.call();
                }));
            }
            gate.countDown();
            List<T> results = new ArrayList<>();
            for (Future<T> future : futures) {
                results.add(future.get(60, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }
}
