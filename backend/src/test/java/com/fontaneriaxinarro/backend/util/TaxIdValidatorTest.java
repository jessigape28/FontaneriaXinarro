package com.fontaneriaxinarro.backend.util;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/** Test unitario del validador de DNI, NIE y CIF. Los números válidos se han calculado con el algoritmo oficial. */
class TaxIdValidatorTest {

    @ParameterizedTest(name = "DNI válido: {0}")
    @ValueSource(strings = { "12345678Z", "00000000T", "99999999R" })
    void validDni(String dni) {
        assertThat(TaxIdValidator.isValid(dni)).isTrue();
    }

    @ParameterizedTest(name = "DNI con letra incorrecta: {0}")
    @ValueSource(strings = { "12345678A", "12345678", "1234567Z", "123456789Z", "ABCDEFGHZ" })
    void invalidDni(String dni) {
        assertThat(TaxIdValidator.isValid(dni)).isFalse();
    }

    @ParameterizedTest(name = "NIE válido: {0}")
    @ValueSource(strings = { "X1234567L", "Y1234567X", "Z1234567R" })
    void validNie(String nie) {
        assertThat(TaxIdValidator.isValid(nie)).isTrue();
    }

    @ParameterizedTest(name = "NIE no válido: {0}")
    @ValueSource(strings = { "X1234567A", "W1234567L", "X123456L" })
    void invalidNie(String nie) {
        assertThat(TaxIdValidator.isValid(nie)).isFalse();
    }

    @ParameterizedTest(name = "NIF especial válido: {0}")
    @ValueSource(strings = { "K1234567L", "L1234567L", "M1234567L" })
    void validSpecialNif(String nif) {
        assertThat(TaxIdValidator.isValid(nif)).isTrue();
    }

    @ParameterizedTest(name = "CIF válido: {0}")
    @ValueSource(strings = {
            "B12345674",   // sociedad limitada: control en cifra
            "H12345674",   // comunidad de propietarios: control en cifra
            "A58818501",   // sociedad anónima
            "Q2826000H",   // organismo: el control tiene que ser letra
            "P0000000J" })
    void validCif(String cif) {
        assertThat(TaxIdValidator.isValid(cif)).isTrue();
    }

    @ParameterizedTest(name = "CIF no válido: {0}")
    @ValueSource(strings = {
            "B12345675",   // control equivocado
            "B1234567D",   // en una S.L. el control no puede ser letra
            "Q28260008",   // en un organismo el control no puede ser cifra
            "I12345674",   // letra de forma jurídica que no existe
            "B1234567" })
    void invalidCif(String cif) {
        assertThat(TaxIdValidator.isValid(cif)).isFalse();
    }

    @ParameterizedTest(name = "vacío o nulo: {0}")
    @NullAndEmptySource
    @ValueSource(strings = { "   ", "-" })
    void emptyIsInvalid(String value) {
        assertThat(TaxIdValidator.isValid(value)).isFalse();
    }

    @Test
    @DisplayName("acepta minúsculas, espacios, puntos y guiones")
    void toleratesFormatting() {
        assertThat(TaxIdValidator.isValid("12345678-z")).isTrue();
        assertThat(TaxIdValidator.isValid(" b 12.345.674 ")).isTrue();
        assertThat(TaxIdValidator.isValid("x-1234567-l")).isTrue();
    }

    @Test
    @DisplayName("normaliza a mayúsculas y sin separadores")
    void normalizes() {
        assertThat(TaxIdValidator.normalize(" b-12.345.674 ")).isEqualTo("B12345674");
        assertThat(TaxIdValidator.normalize("12345678/z")).isEqualTo("12345678Z");
        assertThat(TaxIdValidator.normalize(null)).isNull();
    }
}
