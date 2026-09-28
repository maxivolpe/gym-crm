package com.gymcrm;

import com.gymcrm.actuator.health.TrainingTypeCatalogHealthIndicator;
import com.gymcrm.dao.TrainingTypeDao;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.actuate.health.Status;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import javax.sql.DataSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * En stg y prod Hibernate no crea el esquema: lo crea {@code db/postgresql/schema.sql}, siembra el
 * catalogo {@code db/postgresql/data.sql} y Hibernate solo lo VALIDA contra las @Entity. Este test
 * reproduce exactamente esa configuracion sobre H2 en modo PostgreSQL, para detectar sin un servidor
 * real que el script y las entidades se desalinearon: si falta una tabla o columna, o cambia un
 * tipo, {@code ddl-auto=validate} hace fallar el arranque del contexto.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:pgschemait;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.sql.init.mode=always",
        "spring.sql.init.schema-locations=classpath:db/postgresql/schema.sql",
        "spring.sql.init.data-locations=classpath:db/postgresql/data.sql"})
class PostgresSchemaScriptsIntegrationTest {

    private static final long CATALOG_SIZE = 6;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private TrainingTypeDao trainingTypeDao;

    @Autowired
    private TrainingTypeCatalogHealthIndicator catalogHealth;

    @Test
    void elEsquemaDelScriptPasaLaValidacionDeHibernateYElCatalogoQuedaSembrado() {
        // Llegar hasta aca ya prueba la validacion: con un esquema incompatible el contexto no levanta.
        assertEquals(CATALOG_SIZE, trainingTypeDao.count());
        assertEquals(Status.UP, catalogHealth.health().getStatus());
    }

    @Test
    void sinUsuariosDeDemo_soloElCatalogo() {
        Integer users = new JdbcTemplate(dataSource).queryForObject("select count(*) from users", Integer.class);

        assertEquals(0, users);
    }

    @Test
    void losScriptsSonIdempotentes_seEjecutanEnCadaArranqueSinDuplicarNiFallar() {
        new ResourceDatabasePopulator(
                new ClassPathResource("db/postgresql/schema.sql"),
                new ClassPathResource("db/postgresql/data.sql")).execute(dataSource);

        assertEquals(CATALOG_SIZE, trainingTypeDao.count());
    }
}
