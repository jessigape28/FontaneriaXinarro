import { Monitor, Moon, Sun } from 'lucide-react';
import { useThemeStore } from '../store/themeStore';

const OPTIONS = [
    { mode: 'light', label: 'Claro', icon: Sun },
    { mode: 'dark', label: 'Oscuro', icon: Moon },
    { mode: 'system', label: 'Automático', icon: Monitor },
];

/** Selector de tema con las tres opciones: claro, oscuro o el del ordenador. */
export function ThemeSegmented({ className = '' }) {
    const mode = useThemeStore((state) => state.mode);
    const setMode = useThemeStore((state) => state.setMode);

    return (
        <div
            role="radiogroup"
            aria-label="Tema de la interfaz"
            className={`inline-flex rounded-lg border border-slate-200 bg-slate-50 p-0.5 ${className}`}
        >
            {OPTIONS.map(({ mode: value, label, icon: Icon }) => (
                <button
                    key={value}
                    type="button"
                    role="radio"
                    aria-checked={mode === value}
                    onClick={() => setMode(value)}
                    className={`inline-flex flex-1 items-center justify-center gap-1.5 whitespace-nowrap rounded-md px-2.5 py-1.5 text-sm font-medium transition ${
                        mode === value
                            ? 'bg-white text-blue-700 shadow-sm'
                            : 'text-slate-500 hover:text-slate-800'
                    }`}
                >
                    <Icon size={15} aria-hidden="true" />
                    {label}
                </button>
            ))}
        </div>
    );
}

/** Botón de la barra superior: alterna entre claro y oscuro con un clic. */
export function ThemeQuickToggle() {
    const setMode = useThemeStore((state) => state.setMode);
    // Se mira el tema que se está viendo ahora (también si el modo es "automático"), no solo el elegido.
    const mode = useThemeStore((state) => state.mode);
    const isDark = document.documentElement.classList.contains('dark') || mode === 'dark';

    return (
        <button
            type="button"
            onClick={() => setMode(document.documentElement.classList.contains('dark') ? 'light' : 'dark')}
            title={isDark ? 'Cambiar a tema claro' : 'Cambiar a tema oscuro'}
            aria-label={isDark ? 'Cambiar a tema claro' : 'Cambiar a tema oscuro'}
            className="inline-flex h-9 w-9 items-center justify-center rounded-lg border border-slate-200 bg-white text-slate-600 transition hover:bg-slate-50 hover:text-slate-900"
        >
            {isDark ? <Sun size={18} aria-hidden="true" /> : <Moon size={18} aria-hidden="true" />}
        </button>
    );
}
