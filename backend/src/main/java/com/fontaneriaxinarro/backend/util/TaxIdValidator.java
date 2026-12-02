package com.fontaneriaxinarro.backend.util;

import java.util.regex.Pattern;

/**
 * Validación de identificadores fiscales españoles: DNI, NIE y CIF/NIF de personas jurídicas, incluyendo el
 * dígito o la letra de control. Comprueba que el documento es matemáticamente válido; no que exista.
 *
 * - DNI: 8 cifras y una letra de control (12345678Z).
 * - NIE: X, Y o Z, 7 cifras y una letra de control (X1234567L).
 * - NIF especial (K, L, M): 7 cifras y letra de control, para menores y extranjeros sin NIE.
 * - CIF: letra de la forma jurídica, 7 cifras y un control, que es cifra o letra según la forma (B12345674).
 */
public final class TaxIdValidator {

    private static final String DNI_LETTERS = "TRWAGMYFPDXBNJZSQVHLCKE";
    private static final String CIF_CONTROL_LETTERS = "JABCDEFGHI";

    private static final Pattern DNI = Pattern.compile("\\d{8}[A-Z]");
    private static final Pattern NIE = Pattern.compile("[XYZ]\\d{7}[A-Z]");
    private static final Pattern SPECIAL_NIF = Pattern.compile("[KLM]\\d{7}[A-Z]");
    private static final Pattern CIF = Pattern.compile("[ABCDEFGHJNPQRSUVW]\\d{7}[0-9A-J]");

    private TaxIdValidator() {
    }

    /** Mayúsculas y sin espacios, guiones, puntos ni barras: "b-12.345.674" → "B12345674". Null se queda en null. */
    public static String normalize(String value) {
        if (value == null) {
            return null;
        }

        return value.replaceAll("[\\s\\-./]", "").toUpperCase();
    }

    /** Indica si el valor (ya normalizado o no) es un DNI, NIE o CIF válido. */
    public static boolean isValid(String value) {
        String id = normalize(value);

        if (id == null || id.isEmpty()) {
            return false;
        }

        if (DNI.matcher(id).matches()) {
            return id.charAt(8) == dniLetter(Integer.parseInt(id.substring(0, 8)));
        }

        if (NIE.matcher(id).matches()) {
            int prefix = "XYZ".indexOf(id.charAt(0));

            return id.charAt(8) == dniLetter(Integer.parseInt(prefix + id.substring(1, 8)));
        }

        if (SPECIAL_NIF.matcher(id).matches()) {
            return id.charAt(8) == dniLetter(Integer.parseInt(id.substring(1, 8)));
        }

        if (CIF.matcher(id).matches()) {
            return isValidCif(id);
        }

        return false;
    }

    private static char dniLetter(int number) {
        return DNI_LETTERS.charAt(number % 23);
    }

    private static boolean isValidCif(String cif) {
        int sum = 0;

        // Posiciones pares (2.ª, 4.ª y 6.ª cifra) suman tal cual; las impares (1.ª, 3.ª, 5.ª y 7.ª) se duplican
        // y se suman las cifras del resultado.
        for (int i = 1; i <= 7; i++) {
            int digit = cif.charAt(i) - '0';

            if (i % 2 == 0) {
                sum += digit;
            } else {
                int doubled = digit * 2;
                sum += doubled / 10 + doubled % 10;
            }
        }

        int controlDigit = (10 - sum % 10) % 10;
        char control = cif.charAt(8);
        char first = cif.charAt(0);

        // Algunas formas jurídicas exigen letra de control, otras cifra y el resto admiten cualquiera.
        boolean mustBeLetter = "PQRSNW".indexOf(first) >= 0;
        boolean mustBeDigit = "ABEH".indexOf(first) >= 0;

        char expectedLetter = CIF_CONTROL_LETTERS.charAt(controlDigit);
        char expectedDigit = (char) ('0' + controlDigit);

        if (mustBeLetter) {
            return control == expectedLetter;
        }

        if (mustBeDigit) {
            return control == expectedDigit;
        }

        return control == expectedLetter || control == expectedDigit;
    }
}
