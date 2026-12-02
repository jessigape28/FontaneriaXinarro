import { create } from 'zustand';
import { getDashboard } from '../api/dashboard';

// Cifras del resumen general. Las usan la pantalla de inicio y los contadores del menú lateral.
export const useDashboardStore = create((set) => ({
    summary: null,
    loading: false,
    error: null,

    fetchSummary: async () => {
        set({ loading: true, error: null });

        try {
            set({ summary: await getDashboard(), loading: false });
        } catch (err) {
            console.error('Error fetching dashboard', err);
            set({ error: 'No se ha podido cargar el resumen', loading: false });
        }
    },

    clear: () => set({ summary: null, error: null }),
}));
