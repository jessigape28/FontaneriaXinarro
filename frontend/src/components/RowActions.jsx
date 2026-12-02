import { Link } from 'react-router-dom';

const TONES = {
    default: 'text-slate-500 hover:bg-slate-100 hover:text-slate-900',
    primary: 'text-blue-600 hover:bg-blue-50',
    danger: 'text-red-600 hover:bg-red-50',
};

const baseClass =
    'inline-flex h-8 w-8 items-center justify-center rounded-lg transition focus:outline-none focus:ring-2 focus:ring-blue-300';

// El clic en un botón de la fila no debe contar también como clic en la fila (que abre el detalle).
const stop = (event) => event.stopPropagation();

/** Botón cuadrado con un icono; el texto va como tooltip y para lectores de pantalla. */
export function IconButton({ icon: Icon, label, onClick, tone = 'default', disabled = false }) {
    return (
        <button
            type="button"
            title={label}
            aria-label={label}
            disabled={disabled}
            onClick={(event) => {
                stop(event);
                onClick?.(event);
            }}
            className={`${baseClass} ${TONES[tone]} disabled:opacity-50`}
        >
            <Icon size={17} aria-hidden="true" />
        </button>
    );
}

/** Igual que IconButton, pero es un enlace a otra pantalla. */
export function IconLink({ icon: Icon, label, to, tone = 'default' }) {
    return (
        <Link to={to} title={label} aria-label={label} onClick={stop} className={`${baseClass} ${TONES[tone]}`}>
            <Icon size={17} aria-hidden="true" />
        </Link>
    );
}
