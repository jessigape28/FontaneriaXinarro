package com.fontaneriaxinarro.backend.model.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import com.fontaneriaxinarro.backend.model.enums.InvoiceChangeKind;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Registro de un cambio hecho sobre una factura de venta ya emitida: cuándo, quién, por qué y
 * qué cambió exactamente. Es un historial de solo escritura: la aplicación nunca lo modifica ni
 * lo borra.
 */
@Entity
@Table(name = "sales_invoice_changes")
@Getter
@Setter
@NoArgsConstructor
public class SalesInvoiceChange {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "sales_invoice_id", nullable = false)
    private SalesInvoice salesInvoice;

    @Column(name = "changed_at", nullable = false)
    private LocalDateTime changedAt;

    @ManyToOne
    @JoinColumn(name = "changed_by_id", nullable = false)
    private User changedBy;

    @Column(nullable = false, length = 500)
    private String reason;

    // Los apuntes anteriores a esta columna tienen null y se tratan como CHANGE.
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private InvoiceChangeKind kind;

    // Una línea de texto por cada diferencia, separadas por salto de línea.
    @Column(nullable = false, columnDefinition = "TEXT")
    private String summary;
}
