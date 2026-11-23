package com.fontaneriaxinarro.backend.repository;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.fontaneriaxinarro.backend.model.entity.PurchaseInvoice;
import com.fontaneriaxinarro.backend.model.enums.InvoiceStatus;

public interface IPurchaseInvoiceRepository extends JpaRepository<PurchaseInvoice, Long> {

    // El número solo es único dentro de un mismo proveedor (sin distinguir mayúsculas).
    boolean existsBySupplierIdAndNumberIgnoreCase(Long supplierId, String number);

    // Igual, pero ignorando una factura (la que se está editando).
    boolean existsBySupplierIdAndNumberIgnoreCaseAndIdNot(Long supplierId, String number, Long id);

    List<PurchaseInvoice> findBySupplierId(Long supplierId);

    List<PurchaseInvoice> findByStatus(InvoiceStatus status);

    List<PurchaseInvoice> findByIssueDateBetween(LocalDate startDate, LocalDate endDate);

    boolean existsBySupplierId(Long supplierId);
}
