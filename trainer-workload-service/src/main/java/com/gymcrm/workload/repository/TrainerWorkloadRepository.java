package com.gymcrm.workload.repository;

import com.gymcrm.workload.domain.TrainerWorkload;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

/**
 * Acceso a los resumenes de horas. Spring Data genera la implementacion en tiempo de ejecucion:
 * {@code findById}, {@code saveAndFlush}, etc. vienen de {@link JpaRepository}.
 */
public interface TrainerWorkloadRepository extends JpaRepository<TrainerWorkload, String> {

    /**
     * Carga el trainer y BLOQUEA su fila ({@code SELECT ... FOR UPDATE}) hasta que termina la
     * transaccion. Asi, dos avisos simultaneos para el mismo trainer se ejecutan uno despues del otro
     * y no se pisan el calculo (el segundo espera y lee el valor ya actualizado por el primero).
     * Debe llamarse dentro de una transaccion.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select w from TrainerWorkload w where w.username = :username")
    Optional<TrainerWorkload> findForUpdateByUsername(@Param("username") String username);
}