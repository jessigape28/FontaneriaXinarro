package com.fontaneriaxinarro.backend.model.enums;

// Tipo de apunte del historial de una factura. CHANGE: edición de datos o anulación;
// PAYMENT: cobro registrado; PAYMENT_UNDO: cobro deshecho.
public enum InvoiceChangeKind {
    CHANGE, PAYMENT, PAYMENT_UNDO
}
