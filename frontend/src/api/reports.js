import api from './api';

// Los filtros vacíos no se envían. Fechas 'AAAA-MM-DD' de emisión; paid: true | false | undefined.
const clean = (params) =>
    Object.fromEntries(Object.entries(params).filter(([, value]) => value !== '' && value != null));

export const getSalesInvoicesReport = (filters) =>
    api.get('/reports/sales-invoices', { params: clean(filters) }).then((response) => response.data);

export const getSalesPaymentsReport = (filters) =>
    api.get('/reports/sales-payments', { params: clean(filters) }).then((response) => response.data);
