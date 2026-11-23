package com.fontaneriaxinarro.backend.model.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import com.fontaneriaxinarro.backend.model.enums.InvoiceStatus;

/** Listado de facturas de compra de un periodo, con los totales sumados en el servidor (base, IVA soportado, total). */
public record PurchaseInvoiceReportDTO(
    List<Row> rows,
    BigDecimal totalSubtotal,
    BigDecimal totalIva,
    BigDecimal total,
    BigDecimal totalPaid,
    BigDecimal totalPending,
    // Base y cuota de IVA soportado por tipo de IVA, para la declaración trimestral.
    List<VatBreakdownDTO> vatBreakdown
) {
    public record Row(
        Long id,
        // Número de la factura del proveedor.
        String number,
        LocalDate issueDate,
        String supplierName,
        String supplierTaxId,
        BigDecimal subtotal,
        BigDecimal ivaAmount,
        BigDecimal total,
        InvoiceStatus status,
        BigDecimal paidAmount,
        BigDecimal pendingAmount
    ) {}
}
