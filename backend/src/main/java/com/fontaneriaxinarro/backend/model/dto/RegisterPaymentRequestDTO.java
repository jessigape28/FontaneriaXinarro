package com.fontaneriaxinarro.backend.model.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.fontaneriaxinarro.backend.model.enums.PaymentOption;

// Cobro de un vencimiento. Si amount es menor que el importe del vencimiento, es una entrega a cuenta.
// paymentDate vacío = hoy.
public record RegisterPaymentRequestDTO(
    BigDecimal amount,
    LocalDate paymentDate,
    PaymentOption method
) {}
