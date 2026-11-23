package com.fontaneriaxinarro.backend.model.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import com.fontaneriaxinarro.backend.model.enums.InvoiceStatus;

/**
 * Listado de facturas de venta emitidas para un periodo, con los totales ya sumados en el servidor
 * (las rectificativas van en negativo, así que compensan a las facturas que anulan).
 */
public record SalesInvoiceReportDTO(
    List<Row> rows,
    BigDecimal totalSubtotal,
    BigDecimal totalIva,
    BigDecimal total,
    BigDecimal totalPaid,
    BigDecimal totalPending,
    // Base y cuota por tipo de IVA, para la declaración trimestral.
    List<VatBreakdownDTO> vatBreakdown
) {
    public record Row(
        Long id,
        String number,
        LocalDate issueDate,
        String customerName,
        String customerTaxId,
        BigDecimal subtotal,
        BigDecimal ivaAmount,
        BigDecimal total,
        InvoiceStatus status,
        // Si es una rectificativa: la factura que anula.
        String rectifiedInvoiceNumber,
        BigDecimal paidAmount,
        BigDecimal pendingAmount
    ) {}
}
