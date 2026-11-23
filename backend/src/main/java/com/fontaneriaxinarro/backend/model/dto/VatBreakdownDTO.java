package com.fontaneriaxinarro.backend.model.dto;

import java.math.BigDecimal;

import com.fontaneriaxinarro.backend.model.enums.IvaType;

/** Base imponible y cuota de IVA de un tipo de IVA (por ejemplo, todo lo facturado al 21 % en el periodo). */
public record VatBreakdownDTO(
    IvaType ivaType,
    BigDecimal base,
    BigDecimal vat
) {}
