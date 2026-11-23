const currencyFormatter = new Intl.NumberFormat('es-ES', {
    style: 'currency',
    currency: 'EUR',
});

export const formatCurrency = (value) => currencyFormatter.format(value);

// El backend manda las fechas como 'AAAA-MM-DD'. Se reordenan a mano en vez de
// pasar por new Date(), que interpretaría la fecha en UTC y podría mostrar el día anterior.
export const formatDate = (value) => {
    if (!value) return '';

    const [year, month, day] = value.split('-');

    return `${day}/${month}/${year}`;
};

// El backend manda fecha y hora como 'AAAA-MM-DDTHH:MM:SS...'; se muestra como 'DD/MM/AAAA HH:MM'.
export const formatDateTime = (value) => {
    if (!value) return '';

    const [date, time = ''] = value.split('T');

    return `${formatDate(date)} ${time.slice(0, 5)}`.trim();
};

// Fecha de hoy como 'AAAA-MM-DD' en hora local (toISOString daría la de UTC, que puede ser otro día).
export const todayISO = () => {
    const today = new Date();
    const month = String(today.getMonth() + 1).padStart(2, '0');
    const day = String(today.getDate()).padStart(2, '0');

    return `${today.getFullYear()}-${month}-${day}`;
};

// Suma días a una fecha 'AAAA-MM-DD' y devuelve otra 'AAAA-MM-DD'. Trabaja en hora local, sin pasar por UTC.
export const addDays = (value, days) => {
    const [year, month, day] = value.split('-').map(Number);
    const date = new Date(year, month - 1, day + days);

    return [
        date.getFullYear(),
        String(date.getMonth() + 1).padStart(2, '0'),
        String(date.getDate()).padStart(2, '0'),
    ].join('-');
};

// Días completos transcurridos desde una fecha 'AAAA-MM-DD' hasta hoy.
export const daysSince = (value) => {
    if (!value) return 0;

    const [year, month, day] = value.split('-').map(Number);
    const date = new Date(year, month - 1, day);
    const today = new Date();
    const todayMidnight = new Date(today.getFullYear(), today.getMonth(), today.getDate());

    return Math.round((todayMidnight - date) / 86400000);
};
