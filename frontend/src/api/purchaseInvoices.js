import api from './api';

export const getPurchaseInvoices = () =>
    api.get('/purchase-invoices').then((response) => response.data);

export const getPurchaseInvoice = (id) =>
    api.get(`/purchase-invoices/${id}`).then((response) => response.data);

export const createPurchaseInvoice = (purchaseInvoice) =>
    api.post('/purchase-invoices', purchaseInvoice).then((response) => response.data);

export const updatePurchaseInvoice = (id, purchaseInvoice) =>
    api.put(`/purchase-invoices/${id}`, purchaseInvoice).then((response) => response.data);

export const deletePurchaseInvoice = (id) =>
    api.delete(`/purchase-invoices/${id}`);

// payment: { amount, paymentDate (opcional, vacío = hoy), method }
export const payPurchaseInvoicePayment = (id, paymentId, payment) =>
    api.post(`/purchase-invoices/${id}/payments/${paymentId}/pay`, payment).then((response) => response.data);

export const undoPurchaseInvoicePayment = (id, paymentId) =>
    api.post(`/purchase-invoices/${id}/payments/${paymentId}/undo`, {}).then((response) => response.data);
