package com.gymcrm.workload.repository;

import com.gymcrm.workload.domain.TrainerWorkload;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.YearMonth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Prueba el mapeo JPA contra una H2 en memoria real: que el agregado se guarde y se lea completo, y
 * que sacar un mes de la lista borre su fila. {@code em.clear()} vacia el cache de la sesion para
 * que cada lectura vaya de verdad a la base y no devuelva el mismo objeto en memoria.
 */
@DataJpaTest
class TrainerWorkloadRepositoryTest {

    private static final YearMonth OCTOBER = YearMonth.of(2026, 10);
    private static final YearMonth NOVEMBER = YearMonth.of(2026, 11);

    @Autowired
    private TrainerWorkloadRepository repository;

    @Autowired
    private TestEntityManager em;

    @Test
    @DisplayName("guarda un trainer con sus meses y lo recupera completo")
    void guardaYRecuperaElTrainerConSusMeses() {
        TrainerWorkload workload = new TrainerWorkload("John.Doe", "John", "Doe", true);
        workload.addMinutes(OCTOBER, 90);
        workload.addMinutes(NOVEMBER, 30);
        repository.saveAndFlush(workload);
        em.clear();

        TrainerWorkload found = repository.findById("John.Doe").orElseThrow();

        assertThat(found.getFirstName()).isEqualTo("John");
        assertThat(found.getLastName()).isEqualTo("Doe");
        assertThat(found.isActive()).isTrue();
        assertThat(found.minutesOf(OCTOBER)).isEqualTo(90);
        assertThat(found.minutesOf(NOVEMBER)).isEqualTo(30);
    }

    @Test
    @DisplayName("sacar un mes del trainer borra su fila de la base")
    void quitarUnMes_borraLaFila() {
        TrainerWorkload workload = new TrainerWorkload("John.Doe", "John", "Doe", true);
        workload.addMinutes(OCTOBER, 90);
        workload.addMinutes(NOVEMBER, 30);
        repository.saveAndFlush(workload);
        em.clear();

        TrainerWorkload loaded = repository.findById("John.Doe").orElseThrow();
        loaded.subtractMinutes(OCTOBER, 90);
        repository.saveAndFlush(loaded);
        em.clear();

        assertThat(countMonthRows()).isEqualTo(1);
        assertThat(repository.findById("John.Doe").orElseThrow().minutesOf(OCTOBER)).isZero();
    }

    @Test
    @DisplayName("actualizar los minutos de un mes existente modifica la misma fila")
    void sumarEnUnMesExistente_noDuplicaLaFila() {
        TrainerWorkload workload = new TrainerWorkload("John.Doe", "John", "Doe", true);
        workload.addMinutes(OCTOBER, 60);
        repository.saveAndFlush(workload);
        em.clear();

        TrainerWorkload loaded = repository.findById("John.Doe").orElseThrow();
        loaded.addMinutes(OCTOBER, 30);
        repository.saveAndFlush(loaded);
        em.clear();

        assertThat(countMonthRows()).isEqualTo(1);
        assertThat(repository.findById("John.Doe").orElseThrow().minutesOf(OCTOBER)).isEqualTo(90);
    }

    @Test
    @DisplayName("findForUpdateByUsername devuelve el trainer (bloqueando su fila) o vacio si no existe")
    void findForUpdate_devuelveElTrainerOVacio() {
        repository.saveAndFlush(new TrainerWorkload("John.Doe", "John", "Doe", true));
        em.clear();

        assertThat(repository.findForUpdateByUsername("John.Doe")).isPresent();
        assertThat(repository.findForUpdateByUsername("Nadie.Existe")).isEmpty();
    }

    @Test
    @DisplayName("un trainer es 'nuevo' hasta que se guarda o se carga de la base")
    void isNew_pasaAFalsoAlGuardarYAlCargar() {
        TrainerWorkload workload = new TrainerWorkload("John.Doe", "John", "Doe", true);
        assertThat(workload.isNew()).isTrue();
        assertThat(workload.getId()).isEqualTo("John.Doe");

        repository.saveAndFlush(workload);
        assertThat(workload.isNew()).isFalse();
        em.clear();

        assertThat(repository.findById("John.Doe").orElseThrow().isNew()).isFalse();
    }

    /**
     * Regresion de un bug real de concurrencia: con merge, guardar un trainer "nuevo" cuyo username ya
     * existia NO fallaba, sino que pisaba al existente y borraba sus meses (se perdian minutos sin ningun
     * error). Se usan meses DISTINTOS a proposito: con el mismo mes la restriccion unica lo disimulaba.
     */
    @Test
    @DisplayName("guardar un trainer nuevo con un username que ya existe falla, en vez de pisar al existente")
    void guardarNuevoConUsernameExistente_fallaEnVezDePisar() {
        TrainerWorkload original = new TrainerWorkload("John.Doe", "John", "Doe", true);
        original.addMinutes(OCTOBER, 90);
        repository.saveAndFlush(original);
        em.clear();

        TrainerWorkload duplicate = new TrainerWorkload("John.Doe", "Otro", "Nombre", false);
        duplicate.addMinutes(NOVEMBER, 5);

        assertThatThrownBy(() -> repository.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private long countMonthRows() {
        return em.getEntityManager()
                .createQuery("select count(m) from MonthlyWorkload m", Long.class)
                .getSingleResult();
    }
}