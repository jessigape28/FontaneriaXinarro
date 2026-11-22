package com.fontaneriaxinarro.backend.model.dto;

import java.time.LocalDateTime;
import java.util.List;

public record SalesInvoiceChangeDTO(
    Long id,
    LocalDateTime changedAt,
    String changedByUsername,
    String reason,
    List<String> changes
) {}
