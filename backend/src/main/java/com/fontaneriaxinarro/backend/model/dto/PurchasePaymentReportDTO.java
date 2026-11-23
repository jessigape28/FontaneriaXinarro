package com.fontaneriaxinarro.backend.model.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import com.fontaneriaxinarro.backend.model.enums.InvoiceStatus;
import com.fontaneriaxinarro.backend.model.enums.PaymentOption;

/** Listado de vencimientos y pagos de las facturas de compra, con los totales pagado y pendiente. */
public record PurchasePaymentReportDTO(
    List<Row> rows,
    BigDecimal totalPaid,
    BigDecimal totalPending
) {
    public record Row(
        Long paymentId,
        Long invoiceId,
        String invoiceNumber,
        LocalDate issueDate,
        InvoiceStatus invoiceStatus,
        String supplierName,
        LocalDate dueDate,
        BigDecimal amount,
        boolean paid,
        LocalDate paymentDate,
        PaymentOption method
    ) {}
}
