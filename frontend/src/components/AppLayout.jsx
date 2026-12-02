import { useEffect, useState } from 'react';
import { Link, Outlet, useLocation } from 'react-router-dom';
import { ChevronRight, Menu, Plus } from 'lucide-react';
import { useDashboardStore } from '../store/dashboardStore';
import { getCrumbs } from './navigation';
import Sidebar from './Sidebar';
import { ThemeQuickToggle } from './ThemeControls';
import UserMenu from './UserMenu';
import { buttonPrimary } from './uiClasses';

/**
 * Estructura de la aplicación: menú lateral, barra superior (migas de pan, acción rápida, tema y usuario)
 * y el contenido de cada pantalla. En pantallas pequeñas el menú se recoge detrás de un botón.
 */
export default function AppLayout() {
    const [menuOpen, setMenuOpen] = useState(false);
    const { pathname } = useLocation();
    const fetchSummary = useDashboardStore((state) => state.fetchSummary);

    // Los contadores del menú se refrescan al cambiar de pantalla, para que reflejen lo último que se hizo.
    useEffect(() => {
        fetchSummary();
    }, [fetchSummary, pathname]);

    // Con el menú abierto en pantalla pequeña, Escape lo cierra.
    useEffect(() => {
        if (!menuOpen) return undefined;

        const onKeyDown = (event) => {
            if (event.key === 'Escape') setMenuOpen(false);
        };

        document.addEventListener('keydown', onKeyDown);

        return () => document.removeEventListener('keydown', onKeyDown);
    }, [menuOpen]);

    const crumbs = getCrumbs(pathname);

    return (
        <div className="min-h-screen text-slate-900">
            <Sidebar open={menuOpen} onClose={() => setMenuOpen(false)} />

            <div className="lg:pl-64">
                <header className="sticky top-0 z-20 flex h-16 items-center gap-3 border-b border-slate-200 bg-[color-mix(in_srgb,var(--surface)_88%,transparent)] px-4 backdrop-blur lg:px-8">
                    <button
                        type="button"
                        onClick={() => setMenuOpen(true)}
                        aria-label="Abrir el menú"
                        className="inline-flex h-9 w-9 items-center justify-center rounded-lg border border-slate-200 bg-white text-slate-700 hover:bg-slate-50 lg:hidden"
                    >
                        <Menu size={20} aria-hidden="true" />
                    </button>

                    <nav aria-label="Ruta de navegación" className="flex min-w-0 items-center gap-1.5 text-sm">
                        <span className="hidden whitespace-nowrap font-semibold text-blue-600 xl:inline">Fontanería Xinarro</span>
                        {crumbs.map((crumb, index) => (
                            <span key={crumb.label} className="flex min-w-0 items-center gap-1.5">
                                <ChevronRight
                                    size={14}
                                    aria-hidden="true"
                                    // El primer separador va detrás de la marca, que solo se ve en pantallas anchas.
                                    className={`hidden shrink-0 text-slate-400 ${index === 0 ? 'xl:block' : 'sm:block'}`}
                                />
                                {crumb.to ? (
                                    <Link to={crumb.to} className="truncate text-slate-500 hover:text-slate-900">
                                        {crumb.label}
                                    </Link>
                                ) : (
                                    <span className="truncate font-semibold text-slate-900">{crumb.label}</span>
                                )}
                            </span>
                        ))}
                    </nav>

                    <div className="ml-auto flex items-center gap-2 sm:gap-3">
                        <Link to="/sales-invoices/new" className={`${buttonPrimary} whitespace-nowrap px-3 sm:px-4`}>
                            <Plus size={18} aria-hidden="true" />
                            <span className="hidden sm:inline">Nueva factura</span>
                            <span className="sr-only sm:hidden">Nueva factura</span>
                        </Link>
                        <ThemeQuickToggle />
                        <UserMenu />
                    </div>
                </header>

                <main className="px-4 py-6 lg:px-8">
                    <div className="mx-auto max-w-7xl">
                        <Outlet />
                    </div>
                </main>
            </div>
        </div>
    );
}
