package com.fontaneriaxinarro.backend.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.fontaneriaxinarro.backend.model.entity.RectificationSequence;

import jakarta.persistence.LockModeType;

public interface IRectificationSequenceRepository extends JpaRepository<RectificationSequence, Integer> {

    // Misma técnica que en las facturas: se bloquea la fila hasta el final de la transacción.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from RectificationSequence s where s.year = :year")
    Optional<RectificationSequence> findByYearForUpdate(@Param("year") Integer year);
}
