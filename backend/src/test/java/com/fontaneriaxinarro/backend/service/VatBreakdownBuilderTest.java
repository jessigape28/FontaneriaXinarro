package com.fontaneriaxinarro.backend.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.fontaneriaxinarro.backend.model.dto.VatBreakdownDTO;
import com.fontaneriaxinarro.backend.model.enums.IvaType;

/** Test unitario (sin base de datos) del desglose de IVA por tipo. */
class VatBreakdownBuilderTest {

    @Test
    @DisplayName("agrupa base y cuota por tipo de IVA, en el orden exento, reducido, general")
    void groupsByType() {
        VatBreakdownBuilder builder = new VatBreakdownBuilder();
        builder.add(IvaType.GENERAL_21, new BigDecimal("100.00"));
        builder.add(IvaType.REDUCED_10, new BigDecimal("50.00"));
        builder.add(IvaType.GENERAL_21, new BigDecimal("200.00"));
        builder.add(IvaType.EXEMPT, new BigDecimal("20.00"));

        List<VatBreakdownDTO> result = builder.build();

        assertThat(result).extracting(VatBreakdownDTO::ivaType)
                .containsExactly(IvaType.EXEMPT, IvaType.REDUCED_10, IvaType.GENERAL_21);
        assertThat(result.get(0).base()).isEqualByComparingTo("20.00");
        assertThat(result.get(0).vat()).isEqualByComparingTo("0.00");
        assertThat(result.get(1).base()).isEqualByComparingTo("50.00");
        assertThat(result.get(1).vat()).isEqualByComparingTo("5.00");
        assertThat(result.get(2).base()).isEqualByComparingTo("300.00");
        assertThat(result.get(2).vat()).isEqualByComparingTo("63.00");
    }

    @Test
    @DisplayName("la cuota se redondea línea a línea, como al guardar la factura")
    void roundsPerLine() {
        VatBreakdownBuilder builder = new VatBreakdownBuilder();
        // 0,50 al 21 % son 0,105 → 0,11 por línea; dos líneas dan 0,22 (y no 0,21 del total de 1,00).
        builder.add(IvaType.GENERAL_21, new BigDecimal("0.50"));
        builder.add(IvaType.GENERAL_21, new BigDecimal("0.50"));

        VatBreakdownDTO general = builder.build().get(0);

        assertThat(general.base()).isEqualByComparingTo("1.00");
        assertThat(general.vat()).isEqualByComparingTo("0.22");
    }

    @Test
    @DisplayName("los importes en negativo (rectificativas) compensan a la factura original")
    void negativesCancelOut() {
        VatBreakdownBuilder builder = new VatBreakdownBuilder();
        builder.add(IvaType.GENERAL_21, new BigDecimal("100.00"));
        builder.add(IvaType.GENERAL_21, new BigDecimal("-100.00"));

        VatBreakdownDTO general = builder.build().get(0);

        assertThat(general.base()).isEqualByComparingTo("0.00");
        assertThat(general.vat()).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName("sin líneas no hay desglose")
    void emptyBuilder() {
        assertThat(new VatBreakdownBuilder().build()).isEmpty();
    }
}
