import { create } from 'zustand';
import {
    createPurchaseInvoice,
    deletePurchaseInvoice,
    getPurchaseInvoices,
    updatePurchaseInvoice,
} from '../api/purchaseInvoices';

export const usePurchaseInvoiceStore = create((set) => ({
    purchaseInvoices: [],
    loading: false,
    error: null,

    fetchPurchaseInvoices: async () => {
        set({ loading: true, error: null });

        try {
            const purchaseInvoices = await getPurchaseInvoices();
            set({ purchaseInvoices, loading: false });
        } catch (err) {
            console.error('Error fetching purchase invoices', err);
            set({ error: 'No se han podido cargar las facturas de compra', loading: false });
        }
    },

    addPurchaseInvoice: async (purchaseInvoice) => {
        const created = await createPurchaseInvoice(purchaseInvoice);

        return created;
    },

    editPurchaseInvoice: async (id, purchaseInvoice) => {
        const updated = await updatePurchaseInvoice(id, purchaseInvoice);

        return updated;
    },

    removePurchaseInvoice: async (id) => {
        await deletePurchaseInvoice(id);
        set((state) => ({
            purchaseInvoices: state.purchaseInvoices.filter((invoice) => invoice.id !== id),
        }));
    },
}));
