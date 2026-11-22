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

// Días completos transcurridos desde una fecha 'AAAA-MM-DD' hasta hoy.
export const daysSince = (value) => {
    if (!value) return 0;

    const [year, month, day] = value.split('-').map(Number);
    const date = new Date(year, month - 1, day);
    const today = new Date();
    const todayMidnight = new Date(today.getFullYear(), today.getMonth(), today.getDate());

    return Math.round((todayMidnight - date) / 86400000);
};
