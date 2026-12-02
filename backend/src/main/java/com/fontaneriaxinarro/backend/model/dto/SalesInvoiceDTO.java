package com.fontaneriaxinarro.backend.model.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import com.fontaneriaxinarro.backend.model.enums.InvoiceStatus;
import com.fontaneriaxinarro.backend.model.enums.PaymentTerm;
import com.fontaneriaxinarro.backend.model.enums.Province;

public record SalesInvoiceDTO(
    Long id,
    String number,
    String reference,
    LocalDate createdAt,
    LocalDate issueDate,
    String invoiceFilePath,
    PaymentTerm paymentTerm,
    BigDecimal subtotal,
    BigDecimal ivaAmount,
    BigDecimal total, 
    InvoiceStatus status,
    String notes,
    Long customerId,
    String customerName,
    String customerSurname,
    List<InvoiceLineDTO> lines,
    List<InvoicePaymentDTO> payments,
    Long createdById,
    String createdByUsername,
    String workDescription,
    // Si es una rectificativa: la factura que anula y el motivo.
    Long rectifiedInvoiceId,
    String rectifiedInvoiceNumber,
    String rectificationReason,
    // Si ha sido anulada por una rectificativa: cuál.
    Long rectifiedByInvoiceId,
    String rectifiedByInvoiceNumber,
    // Destinatario guardado en la factura (lo que se imprime). Null en las facturas anteriores a esta función.
    String billingName,
    String billingTaxId,
    Long billingAddressId,
    String billingStreet,
    String billingPostalCode,
    String billingTown,
    Province billingProvince
) {}
