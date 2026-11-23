package com.fontaneriaxinarro.backend.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import com.fontaneriaxinarro.backend.model.dto.VatBreakdownDTO;
import com.fontaneriaxinarro.backend.model.enums.IvaType;

/**
 * Acumula líneas de factura y devuelve el desglose de IVA por tipo. La cuota se calcula línea a línea y
 * redondeada, igual que al guardar la factura, así que la suma de las cuotas coincide exactamente con el
 * IVA total del listado. Los importes en negativo (rectificativas) restan.
 */
class VatBreakdownBuilder {

    private final Map<IvaType, BigDecimal[]> byType = new EnumMap<>(IvaType.class);

    void add(IvaType ivaType, BigDecimal lineSubtotal) {
        BigDecimal lineVat = lineSubtotal
                .multiply(ivaType.getPorcentaje())
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);

        BigDecimal[] sums = byType.computeIfAbsent(ivaType, key -> new BigDecimal[] { BigDecimal.ZERO, BigDecimal.ZERO });
        sums[0] = sums[0].add(lineSubtotal);
        sums[1] = sums[1].add(lineVat);
    }

    // En el orden de IvaType (exento, reducido, general); solo los tipos que aparecen.
    List<VatBreakdownDTO> build() {
        return byType.entrySet().stream()
                .map(entry -> new VatBreakdownDTO(entry.getKey(), entry.getValue()[0], entry.getValue()[1]))
                .toList();
    }
}
