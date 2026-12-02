// Validación de DNI, NIE y CIF/NIF españoles, con la misma lógica que el servidor (TaxIdValidator.java):
// comprueba el formato y la letra o dígito de control. El servidor vuelve a validar siempre.

const DNI_LETTERS = 'TRWAGMYFPDXBNJZSQVHLCKE';
const CIF_CONTROL_LETTERS = 'JABCDEFGHI';

const DNI = /^\d{8}[A-Z]$/;
const NIE = /^[XYZ]\d{7}[A-Z]$/;
const SPECIAL_NIF = /^[KLM]\d{7}[A-Z]$/;
const CIF = /^[ABCDEFGHJNPQRSUVW]\d{7}[0-9A-J]$/;

export const TAX_ID_ERROR = 'DNI/NIE/CIF no válido: revisa el número y la letra o dígito de control';

// Mayúsculas y sin espacios, guiones, puntos ni barras: "b-12.345.674" → "B12345674".
export const normalizeTaxId = (value) => (value ?? '').replace(/[\s\-./]/g, '').toUpperCase();

const dniLetter = (number) => DNI_LETTERS[number % 23];

const isValidCif = (cif) => {
    let sum = 0;

    // Cifras en posición par (2.ª, 4.ª, 6.ª) suman tal cual; en posición impar se duplican y se suman sus cifras.
    for (let i = 1; i <= 7; i++) {
        const digit = Number(cif[i]);

        if (i % 2 === 0) {
            sum += digit;
        } else {
            const doubled = digit * 2;
            sum += Math.floor(doubled / 10) + (doubled % 10);
        }
    }

    const controlDigit = (10 - (sum % 10)) % 10;
    const control = cif[8];
    const first = cif[0];

    const expectedLetter = CIF_CONTROL_LETTERS[controlDigit];
    const expectedDigit = String(controlDigit);

    if ('PQRSNW'.includes(first)) return control === expectedLetter;
    if ('ABEH'.includes(first)) return control === expectedDigit;

    return control === expectedLetter || control === expectedDigit;
};

export const isValidTaxId = (value) => {
    const id = normalizeTaxId(value);

    if (DNI.test(id)) return id[8] === dniLetter(Number(id.slice(0, 8)));
    if (NIE.test(id)) return id[8] === dniLetter(Number('XYZ'.indexOf(id[0]) + id.slice(1, 8)));
    if (SPECIAL_NIF.test(id)) return id[8] === dniLetter(Number(id.slice(1, 8)));
    if (CIF.test(id)) return isValidCif(id);

    return false;
};
