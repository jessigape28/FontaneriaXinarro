package com.fontaneriaxinarro.backend.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.fontaneriaxinarro.backend.model.entity.SalesInvoice;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import com.fontaneriaxinarro.backend.model.enums.InvoiceStatus;

public interface ISalesInvoiceRepository extends JpaRepository<SalesInvoice, Long> {

    Optional<SalesInvoice> findByNumber(String number);

    List<SalesInvoice> findByCustomerId(Long customerId);

    List<SalesInvoice> findByStatus(InvoiceStatus status);

    List<SalesInvoice> findByStatusNot(InvoiceStatus status);

    // Facturas (todas menos las del estado indicado) que aún no tienen fijados los datos de la empresa.
    List<SalesInvoice> findByStatusNotAndIssuerIsNull(InvoiceStatus status);

    List<SalesInvoice> findByIssueDateBetween(LocalDate startDate, LocalDate endDate);

    boolean existsByCustomerId(Long customerId);

    // La factura rectificativa que anula a la indicada, si existe.
    Optional<SalesInvoice> findByRectifiedInvoiceId(Long rectifiedInvoiceId);
}
