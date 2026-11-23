package com.fontaneriaxinarro.backend.model.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import com.fontaneriaxinarro.backend.model.enums.PaymentTerm;

/**
 * Alta o edición de una factura de compra. number e issueDate son los que figuran en la factura del proveedor.
 * payments (opcional): los vencimientos a mano, para proveedores que dividen el pago. Si no se envían,
 * se crea un único vencimiento por el total, según el plazo de pago.
 */
public record CreatePurchaseInvoiceRequestDTO(
    Long supplierId,
    String number,
    LocalDate issueDate,
    PaymentTerm paymentTerm,
    String notes,
    List<CreateInvoiceLineRequestDTO> lines,
    List<Installment> payments
) {
    public record Installment(LocalDate dueDate, BigDecimal amount) {}
}
