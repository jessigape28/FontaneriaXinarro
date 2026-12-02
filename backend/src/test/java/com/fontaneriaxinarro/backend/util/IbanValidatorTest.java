package com.fontaneriaxinarro.backend.util;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/** Test unitario del validador de IBAN. Los válidos son los IBAN de ejemplo publicados por cada país. */
class IbanValidatorTest {

    @ParameterizedTest(name = "IBAN válido: {0}")
    @ValueSource(strings = {
            "ES9121000418450200051332",
            "ES91 2100 0418 4502 0005 1332",
            "es9121000418450200051332",
            "GB82WEST12345698765432",
            "DE89370400440532013000",
            "FR1420041010050500013M02606",
            "PT50000201231234567890154" })
    void valid(String iban) {
        assertThat(IbanValidator.isValid(iban)).isTrue();
    }

    @ParameterizedTest(name = "IBAN no válido: {0}")
    @ValueSource(strings = {
            "ES9121000418450200051333",      // dígitos de control que no cuadran
            "ES912100041845020005133",       // falta un dígito
            "ES91210004184502000513320",     // sobra un dígito
            "XX0012345",                     // país desconocido y control incorrecto
            "1234567890",                    // sin país
            "ES91-2100-0418-4502-0005-1332"  // los guiones no son separadores admitidos
    })
    void invalid(String iban) {
        assertThat(IbanValidator.isValid(iban)).isFalse();
    }

    @ParameterizedTest(name = "vacío o nulo: {0}")
    @NullAndEmptySource
    @ValueSource(strings = { "   " })
    void emptyIsInvalid(String iban) {
        assertThat(IbanValidator.isValid(iban)).isFalse();
    }

    @Test
    @DisplayName("normaliza a mayúsculas y sin espacios")
    void normalizes() {
        assertThat(IbanValidator.normalize("es91 2100 0418 4502 0005 1332")).isEqualTo("ES9121000418450200051332");
        assertThat(IbanValidator.normalize(null)).isNull();
    }
}
