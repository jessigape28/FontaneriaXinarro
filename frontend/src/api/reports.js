import api from './api';

// Los filtros vacíos no se envían. Fechas 'AAAA-MM-DD'; paid: true | false | undefined.
const clean = (params) =>
    Object.fromEntries(Object.entries(params).filter(([, value]) => value !== '' && value != null));

const get = (url) => (filters) =>
    api.get(url, { params: clean(filters) }).then((response) => response.data);

export const getSalesInvoicesReport = get('/reports/sales-invoices');
export const getSalesPaymentsReport = get('/reports/sales-payments');
export const getPurchaseInvoicesReport = get('/reports/purchase-invoices');
export const getPurchasePaymentsReport = get('/reports/purchase-payments');
