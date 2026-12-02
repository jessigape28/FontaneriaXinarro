package com.fontaneriaxinarro.backend.util;

import java.math.BigInteger;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Validación de IBAN: longitud según el país y dígitos de control (módulo 97 de la norma ISO 13616).
 * Comprueba que el número es matemáticamente válido; no que la cuenta exista.
 */
public final class IbanValidator {

    private static final Pattern SHAPE = Pattern.compile("[A-Z]{2}\\d{2}[A-Z0-9]{1,30}");

    // Longitud total del IBAN en los países más habituales. Si el país no está aquí, solo se comprueba el módulo 97.
    private static final Map<String, Integer> LENGTHS = Map.of(
            "ES", 24, "PT", 25, "FR", 27, "DE", 22, "IT", 27, "GB", 22, "NL", 18, "BE", 16, "AD", 24, "LU", 20);

    private IbanValidator() {
    }

    /** Mayúsculas y sin espacios: "es91 2100 0418 4502 0005 1332" → "ES9121000418450200051332". */
    public static String normalize(String value) {
        return value == null ? null : value.replaceAll("\\s", "").toUpperCase();
    }

    public static boolean isValid(String value) {
        String iban = normalize(value);

        if (iban == null || !SHAPE.matcher(iban).matches()) {
            return false;
        }

        Integer expectedLength = LENGTHS.get(iban.substring(0, 2));

        if (expectedLength != null && iban.length() != expectedLength) {
            return false;
        }

        // Se mueven los cuatro primeros caracteres al final y las letras pasan a números (A=10 ... Z=35).
        String rearranged = iban.substring(4) + iban.substring(0, 4);
        StringBuilder digits = new StringBuilder();

        for (char c : rearranged.toCharArray()) {
            digits.append(Character.isLetter(c) ? String.valueOf(c - 'A' + 10) : String.valueOf(c));
        }

        return new BigInteger(digits.toString()).mod(BigInteger.valueOf(97)).intValue() == 1;
    }
}
