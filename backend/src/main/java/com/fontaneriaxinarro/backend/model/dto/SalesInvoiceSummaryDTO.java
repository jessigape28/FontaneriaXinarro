package com.fontaneriaxinarro.backend.model.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.fontaneriaxinarro.backend.model.enums.InvoiceStatus;
import com.fontaneriaxinarro.backend.model.enums.PaymentTerm;

public record SalesInvoiceSummaryDTO(
    Long id,
    String number,
    String reference,
    LocalDate createdAt,
    LocalDate issueDate,
    BigDecimal total,
    InvoiceStatus status,
    Long customerId,
    String customerName,
    String customerSurname,
    Long createdById,
    String createdByUsername,
    // Si es una rectificativa: el número de la factura que anula.
    String rectifiedInvoiceNumber,
    // Lo que falta por cobrar y el vencimiento pendiente más próximo (null si no hay nada pendiente).
    BigDecimal pendingAmount,
    LocalDate nextDueDate,
    // Al contado: el vencimiento es el mismo día de la emisión y no se avisa de "vencida".
    PaymentTerm paymentTerm
) {}

