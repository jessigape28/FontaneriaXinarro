import { useNavigate } from 'react-router-dom';

/**
 * Fila de tabla que abre otra pantalla al hacer clic en cualquier parte (o con Enter si tiene el foco).
 * Si el clic es el final de seleccionar texto, no navega, para poder copiar un dato sin abrir la fila.
 */
export default function ClickableRow({ to, children, className = '' }) {
    const navigate = useNavigate();

    const open = () => {
        if (window.getSelection()?.toString()) return;
        navigate(to);
    };

    return (
        <tr
            tabIndex={0}
            onClick={open}
            onKeyDown={(event) => {
                if (event.key === 'Enter' && event.target === event.currentTarget) navigate(to);
            }}
            className={`cursor-pointer transition hover:bg-blue-50 focus:bg-blue-50 focus:outline-none ${className}`}
        >
            {children}
        </tr>
    );
}
