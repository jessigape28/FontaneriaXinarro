package com.fontaneriaxinarro.backend.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.fontaneriaxinarro.backend.model.entity.InvoiceSequence;

import jakarta.persistence.LockModeType;

public interface IInvoiceSequenceRepository extends JpaRepository<InvoiceSequence, Integer> {

    // Bloquea la fila hasta el final de la transacción: si dos facturas se emiten a la vez,
    // la segunda espera a que la primera termine y así nunca se reparte el mismo número.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from InvoiceSequence s where s.year = :year")
    Optional<InvoiceSequence> findByYearForUpdate(@Param("year") Integer year);
}
