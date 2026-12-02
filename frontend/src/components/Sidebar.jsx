import { NavLink } from 'react-router-dom';
import { Droplets, X } from 'lucide-react';
import { useDashboardStore } from '../store/dashboardStore';
import { NAV_GROUPS } from './navigation';

// El menú es oscuro en los dos temas, así que aquí no se usa la escala "slate" (que cambia con el tema).
const linkClass = ({ isActive }) =>
    `group flex items-center gap-3 rounded-xl px-3 py-2.5 text-sm font-medium transition ${
        isActive
            ? 'bg-[linear-gradient(135deg,#4f46e5,#7c3aed)] text-white shadow-lg shadow-indigo-950/40'
            : 'text-indigo-100/80 hover:bg-white/10 hover:text-white'
    }`;

/** Contador junto a una opción del menú: lo pendiente, y en rojo si hay algo vencido. */
function Badge({ pending, overdue, label }) {
    if (!pending) return null;

    const title = overdue > 0
        ? `${pending} pendientes de ${label}, ${overdue} vencidas`
        : `${pending} pendientes de ${label}`;

    return (
        <span
            title={title}
            aria-label={title}
            className={`ml-auto min-w-6 rounded-full px-2 py-0.5 text-center text-xs font-semibold ${
                overdue > 0 ? 'bg-red-500/25 text-red-200' : 'bg-emerald-500/20 text-emerald-200'
            }`}
        >
            {pending}
        </span>
    );
}

/**
 * Barra lateral. En pantallas grandes está siempre a la vista; en pantallas pequeñas es un panel que se
 * abre con el botón de menú (open/onClose lo controla AppLayout).
 */
export default function Sidebar({ open, onClose }) {
    const summary = useDashboardStore((state) => state.summary);

    const badges = {
        sales: summary && { pending: summary.sales.pendingCount, overdue: summary.sales.overdueCount, label: 'cobro' },
        purchases: summary && { pending: summary.purchases.pendingCount, overdue: summary.purchases.overdueCount, label: 'pago' },
    };

    return (
        <>
            {open && (
                <div
                    aria-hidden="true"
                    onClick={onClose}
                    className="fixed inset-0 z-30 bg-black/50 backdrop-blur-sm lg:hidden"
                />
            )}

            <aside
                aria-label="Menú principal"
                className={`fixed inset-y-0 left-0 z-40 flex w-64 flex-col bg-[linear-gradient(180deg,var(--sidebar-from),var(--sidebar-to))] text-indigo-100 transition-transform duration-200 lg:translate-x-0 ${
                    open ? 'translate-x-0' : '-translate-x-full'
                }`}
            >
                <div className="flex h-16 shrink-0 items-center gap-3 border-b border-white/10 px-5">
                    <span className="inline-flex h-9 w-9 items-center justify-center rounded-xl bg-[linear-gradient(135deg,#4f46e5,#7c3aed)] text-white shadow-lg shadow-indigo-950/50">
                        <Droplets size={20} aria-hidden="true" />
                    </span>
                    <span className="text-lg font-bold leading-tight text-white">
                        Fontanería <span className="text-indigo-300">Xinarro</span>
                    </span>
                    <button
                        type="button"
                        onClick={onClose}
                        aria-label="Cerrar el menú"
                        className="ml-auto rounded-lg p-1.5 text-indigo-200 hover:bg-white/10 lg:hidden"
                    >
                        <X size={20} aria-hidden="true" />
                    </button>
                </div>

                <nav className="flex-1 space-y-6 overflow-y-auto px-3 py-5">
                    {NAV_GROUPS.map((group) => (
                        <div key={group.label}>
                            <p className="mb-2 px-3 text-[11px] font-semibold uppercase tracking-wider text-indigo-300/60">
                                {group.label}
                            </p>
                            <ul className="space-y-1">
                                {group.items.map((item) => {
                                    const Icon = item.icon;
                                    const badge = item.badge ? badges[item.badge] : null;

                                    return (
                                        <li key={item.to}>
                                            <NavLink to={item.to} end={item.end} onClick={onClose} className={linkClass}>
                                                <Icon size={19} aria-hidden="true" className="shrink-0" />
                                                <span className="truncate">{item.label}</span>
                                                {badge && <Badge {...badge} />}
                                            </NavLink>
                                        </li>
                                    );
                                })}
                            </ul>
                        </div>
                    ))}
                </nav>
            </aside>
        </>
    );
}
