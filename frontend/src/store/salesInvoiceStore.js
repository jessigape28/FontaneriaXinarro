import { create } from 'zustand';
import { createSalesInvoice, deleteSalesInvoice, getSalesInvoices } from '../api/salesInvoices';

export const useSalesInvoiceStore = create((set) => ({
    salesInvoices: [],
    loading: false,
    error: null,

    fetchSalesInvoices: async () => {
        set({ loading: true, error: null });

        try {
            const salesInvoices = await getSalesInvoices();
            set({ salesInvoices, loading: false });
        } catch (err) {
            console.error('Error fetching sales invoices', err);
            set({ error: 'No se han podido cargar las facturas', loading: false });
        }
    },

    addSalesInvoice: async (salesInvoice) => {
        const created = await createSalesInvoice(salesInvoice);

        return created;
    },

    removeSalesInvoice: async (id) => {
        await deleteSalesInvoice(id);
        set((state) => ({
            salesInvoices: state.salesInvoices.filter((invoice) => invoice.id !== id),
        }));
    },
}));
