package com.fontaneriaxinarro.backend.model.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Resumen general: lo pendiente de cobrar y de pagar, lo vencido, y los borradores que llevan demasiado sin emitir. */
public record DashboardDTO(
    Block sales,
    Block purchases,
    // Borradores de venta con más de 15 días sin emitir.
    long staleDrafts
) {

    /**
     * pending: facturas con algo por cobrar (ventas) o por pagar (compras) y su importe.
     * overdue: las que tienen algún vencimiento pasado, sin contar las facturas al contado, que vencen el
     * mismo día de la emisión y no tienen plazo. topOverdue: las más antiguas, para ir a por ellas.
     */
    public record Block(
        long pendingCount,
        BigDecimal pendingAmount,
        long overdueCount,
        BigDecimal overdueAmount,
        List<Overdue> topOverdue
    ) {}

    public record Overdue(
        Long invoiceId,
        String number,
        String partyName,
        // Vencimiento vencido más antiguo de la factura.
        LocalDate dueDate,
        // Suma de sus vencimientos vencidos.
        BigDecimal amount
    ) {}
}
