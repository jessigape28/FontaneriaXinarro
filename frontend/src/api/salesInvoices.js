import api from './api';

export const getSalesInvoices = () =>
    api.get('/sales-invoices').then((response) => response.data);

export const getSalesInvoice = (id) =>
    api.get(`/sales-invoices/${id}`).then((response) => response.data);

export const getSalesInvoiceChanges = (id) =>
    api.get(`/sales-invoices/${id}/changes`).then((response) => response.data);

export const createSalesInvoice = (salesInvoice) =>
    api.post('/sales-invoices', salesInvoice).then((response) => response.data);

export const updateSalesInvoice = (id, salesInvoice) =>
    api.put(`/sales-invoices/${id}`, salesInvoice).then((response) => response.data);

export const rectifySalesInvoice = (id, reason) =>
    api.post(`/sales-invoices/${id}/rectify`, { reason }).then((response) => response.data);

// payment: { amount, paymentDate (opcional, vacío = hoy), method }
export const collectSalesInvoicePayment = (id, paymentId, payment) =>
    api.post(`/sales-invoices/${id}/payments/${paymentId}/collect`, payment).then((response) => response.data);

export const undoSalesInvoicePayment = (id, paymentId, reason) =>
    api.post(`/sales-invoices/${id}/payments/${paymentId}/undo`, { reason }).then((response) => response.data);

// El PDF llega como archivo (blob). download=true pide que el servidor lo ofrezca como descarga.
export const getSalesInvoicePdf = (id) =>
    api.get(`/sales-invoices/${id}/pdf`, { responseType: 'blob' }).then((response) => response.data);

export const issueSalesInvoice = (id) =>
    api.post(`/sales-invoices/${id}/issue`).then((response) => response.data);

export const deleteSalesInvoice = (id) =>
    api.delete(`/sales-invoices/${id}`);
