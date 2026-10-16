package com.gymcrm.console;

import com.gymcrm.facade.GymFacade;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * La demo de consola es opt-in: con {@code gymcrm.console-demo=true} tiene que correr completa
 * (si algun paso lanzara, el contexto ni arrancaria). Base H2 propia para no compartir estado con
 * los otros {@code @SpringBootTest}.
 */
@SpringBootTest(properties = {
        "gymcrm.console-demo=true",
        "spring.datasource.url=jdbc:h2:mem:consoledemo;DB_CLOSE_DELAY=-1"})
class ConsoleRunnerTest {

    @Autowired
    private ApplicationContext context;

    @Autowired
    private GymFacade gymFacade;

    @Test
    void conLaDemoActivada_elRunnerExisteYCorrioTodosSusPasos() {
        assertEquals(1, context.getBeansOfType(ConsoleRunner.class).size());

        // La demo da de alta a Laura.Perez y en el paso "cambio de password" la deja en nuevaPass99.
        assertNotNull(gymFacade.login("Laura.Perez", "nuevaPass99").value());
    }
}
