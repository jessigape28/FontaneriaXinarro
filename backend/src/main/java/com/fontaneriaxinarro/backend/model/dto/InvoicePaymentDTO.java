package com.fontaneriaxinarro.backend.model.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.fontaneriaxinarro.backend.model.enums.PaymentOption;

public record InvoicePaymentDTO(
    Long id,
    LocalDate dueDate,
    BigDecimal amount,
    boolean paid,
    LocalDate paymentDate,
    String receiptFilePath,
    PaymentOption method
) {}
