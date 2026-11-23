package com.fontaneriaxinarro.backend.model.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.fontaneriaxinarro.backend.model.enums.InvoiceStatus;
import com.fontaneriaxinarro.backend.model.enums.PaymentTerm;

public record PurchaseInvoiceSummaryDTO(
    Long id,
    String number,
    LocalDate issueDate,
    BigDecimal total,
    InvoiceStatus status,
    Long supplierId,
    String supplierName,
    Long createdById,
    String createdByUsername,
    // Lo que falta por pagar y el vencimiento pendiente más próximo (null si no queda nada pendiente).
    BigDecimal pendingAmount,
    LocalDate nextDueDate,
    PaymentTerm paymentTerm
) {}
