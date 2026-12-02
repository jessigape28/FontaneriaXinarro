import { create } from 'zustand';

const STORAGE_KEY = 'theme';
const MODES = ['light', 'dark', 'system'];

// localStorage puede no estar disponible (modo privado, datos bloqueados): en ese caso el tema no se recuerda.
const readStoredMode = () => {
    try {
        const stored = localStorage.getItem(STORAGE_KEY);

        return MODES.includes(stored) ? stored : 'system';
    } catch {
        return 'system';
    }
};

const systemPrefersDark = () => window.matchMedia('(prefers-color-scheme: dark)').matches;

// Pone o quita la clase "dark" de <html>, que es lo que activa los estilos oscuros (ver index.css).
export const applyTheme = (mode) => {
    const dark = mode === 'dark' || (mode === 'system' && systemPrefersDark());

    document.documentElement.classList.toggle('dark', dark);
};

/**
 * Tema de la interfaz: 'light', 'dark' o 'system' (el del ordenador). Se recuerda en este navegador.
 * El mismo cálculo se hace en index.html antes de pintar nada, para que no parpadee el tema claro al abrir.
 */
export const useThemeStore = create((set) => ({
    mode: readStoredMode(),

    setMode: (mode) => {
        try {
            localStorage.setItem(STORAGE_KEY, mode);
        } catch {
            // Sin almacenamiento: el cambio vale solo para esta sesión.
        }

        applyTheme(mode);
        set({ mode });
    },
}));

// En modo "system", si el ordenador cambia de claro a oscuro (por la hora, por ejemplo), la aplicación lo sigue.
export const watchSystemTheme = () => {
    const query = window.matchMedia('(prefers-color-scheme: dark)');
    const onChange = () => applyTheme(useThemeStore.getState().mode);

    query.addEventListener('change', onChange);

    return () => query.removeEventListener('change', onChange);
};
