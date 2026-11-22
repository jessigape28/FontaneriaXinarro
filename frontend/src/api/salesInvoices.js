import api from './api';

export const getSalesInvoices = () =>
    api.get('/sales-invoices').then((response) => response.data);

export const getSalesInvoice = (id) =>
    api.get(`/sales-invoices/${id}`).then((response) => response.data);

export const createSalesInvoice = (salesInvoice) =>
    api.post('/sales-invoices', salesInvoice).then((response) => response.data);

export const deleteSalesInvoice = (id) =>
    api.delete(`/sales-invoices/${id}`);
