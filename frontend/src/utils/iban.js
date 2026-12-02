// Validación de IBAN con la misma lógica que el servidor (IbanValidator.java): longitud según el país y
// dígitos de control (módulo 97). El servidor vuelve a validar siempre.

const LENGTHS = { ES: 24, PT: 25, FR: 27, DE: 22, IT: 27, GB: 22, NL: 18, BE: 16, AD: 24, LU: 20 };

export const IBAN_ERROR = 'IBAN no válido: revisa que esté completo y bien escrito';

// Mayúsculas y sin espacios.
export const normalizeIban = (value) => (value ?? '').replace(/\s/g, '').toUpperCase();

// Para mostrarlo en grupos de cuatro: ES91 2100 0418 ...
export const formatIban = (value) => normalizeIban(value).replace(/(.{4})/g, '$1 ').trim();

export const isValidIban = (value) => {
    const iban = normalizeIban(value);

    if (!/^[A-Z]{2}\d{2}[A-Z0-9]{1,30}$/.test(iban)) return false;

    const expected = LENGTHS[iban.slice(0, 2)];
    if (expected && iban.length !== expected) return false;

    // Se mueven los cuatro primeros caracteres al final y las letras pasan a números (A=10 ... Z=35).
    const digits = (iban.slice(4) + iban.slice(0, 4))
        .split('')
        .map((char) => (/[A-Z]/.test(char) ? String(char.charCodeAt(0) - 55) : char))
        .join('');

    return BigInt(digits) % 97n === 1n;
};
