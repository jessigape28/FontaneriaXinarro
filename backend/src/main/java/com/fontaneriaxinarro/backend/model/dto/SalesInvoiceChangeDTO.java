package com.fontaneriaxinarro.backend.model.dto;

import java.time.LocalDateTime;
import java.util.List;

import com.fontaneriaxinarro.backend.model.enums.InvoiceChangeKind;

public record SalesInvoiceChangeDTO(
    Long id,
    LocalDateTime changedAt,
    String changedByUsername,
    String reason,
    List<String> changes,
    InvoiceChangeKind kind
) {}
