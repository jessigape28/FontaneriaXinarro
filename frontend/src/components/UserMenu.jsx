import { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { ChevronDown, LogOut, UserRound } from 'lucide-react';
import { useAuthStore } from '../store/authStore';
import { initialsOf, logout } from '../utils/session';
import { ThemeSegmented } from './ThemeControls';

export function Avatar({ fullName, size = 'h-9 w-9 text-sm' }) {
    return (
        <span
            aria-hidden="true"
            className={`inline-flex shrink-0 items-center justify-center rounded-full bg-[linear-gradient(135deg,#4f46e5,#7c3aed)] font-semibold text-white ${size}`}
        >
            {initialsOf(fullName) || <UserRound size={16} />}
        </span>
    );
}

/** Menú del usuario, en la esquina superior derecha: perfil, tema y cerrar sesión. */
export default function UserMenu() {
    const user = useAuthStore((state) => state.user);
    const [open, setOpen] = useState(false);
    const containerRef = useRef(null);

    // Se cierra al hacer clic fuera o al pulsar Escape.
    useEffect(() => {
        if (!open) return undefined;

        const onPointerDown = (event) => {
            if (containerRef.current && !containerRef.current.contains(event.target)) setOpen(false);
        };
        const onKeyDown = (event) => {
            if (event.key === 'Escape') setOpen(false);
        };

        document.addEventListener('mousedown', onPointerDown);
        document.addEventListener('keydown', onKeyDown);

        return () => {
            document.removeEventListener('mousedown', onPointerDown);
            document.removeEventListener('keydown', onKeyDown);
        };
    }, [open]);

    return (
        <div ref={containerRef} className="relative">
            <button
                type="button"
                onClick={() => setOpen((value) => !value)}
                aria-haspopup="menu"
                aria-expanded={open}
                className="flex items-center gap-2 rounded-lg p-1 pr-2 transition hover:bg-slate-100"
            >
                <Avatar fullName={user.fullName} />
                <span className="hidden whitespace-nowrap text-left leading-tight xl:block">
                    <span className="block text-sm font-medium text-slate-900">{user.fullName}</span>
                    <span className="block text-xs text-slate-500">{user.username}</span>
                </span>
                <ChevronDown size={16} aria-hidden="true" className="hidden text-slate-400 sm:block" />
            </button>

            {open && (
                <div
                    role="menu"
                    className="absolute right-0 z-50 mt-2 w-80 max-w-[calc(100vw-2rem)] rounded-xl border border-slate-200 bg-white p-3 shadow-xl"
                >
                    <div className="flex items-center gap-3 border-b border-slate-100 px-1 pb-3">
                        <Avatar fullName={user.fullName} size="h-10 w-10 text-sm" />
                        <div className="min-w-0">
                            <p className="truncate text-sm font-semibold text-slate-900">{user.fullName}</p>
                            <p className="truncate text-xs text-slate-500">{user.username}</p>
                        </div>
                    </div>

                    <div className="py-3">
                        <p className="mb-2 px-1 text-xs font-semibold uppercase tracking-wide text-slate-500">Tema</p>
                        <ThemeSegmented className="w-full" />
                    </div>

                    <div className="space-y-1 border-t border-slate-100 pt-2">
                        <Link
                            to="/profile"
                            role="menuitem"
                            onClick={() => setOpen(false)}
                            className="flex items-center gap-2 rounded-lg px-2 py-2 text-sm text-slate-700 hover:bg-slate-100"
                        >
                            <UserRound size={16} aria-hidden="true" /> Mi perfil
                        </Link>
                        <button
                            type="button"
                            role="menuitem"
                            onClick={logout}
                            className="flex w-full items-center gap-2 rounded-lg px-2 py-2 text-left text-sm text-red-600 hover:bg-red-50"
                        >
                            <LogOut size={16} aria-hidden="true" /> Cerrar sesión
                        </button>
                    </div>
                </div>
            )}
        </div>
    );
}
