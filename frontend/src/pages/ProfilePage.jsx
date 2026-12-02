import { LogOut } from 'lucide-react';
import { useAuthStore } from '../store/authStore';
import { ThemeSegmented } from '../components/ThemeControls';
import { Avatar } from '../components/UserMenu';
import { buttonSecondary, cardClass } from '../components/uiClasses';
import { logout } from '../utils/session';

function Info({ label, children }) {
    return (
        <div>
            <dt className="text-xs font-semibold uppercase tracking-wide text-slate-500">{label}</dt>
            <dd className="mt-1 text-sm text-slate-900">{children}</dd>
        </div>
    );
}

export default function ProfilePage() {
    const user = useAuthStore((state) => state.user);

    return (
        <section className="mx-auto max-w-2xl space-y-6">
            <div>
                <h2 className="text-2xl font-bold text-slate-900">Mi perfil</h2>
                <p className="mt-1 text-slate-500">Los datos de tu cuenta y cómo quieres ver la aplicación.</p>
            </div>

            <div className={cardClass}>
                <div className="flex items-center gap-4">
                    <Avatar fullName={user.fullName} size="h-16 w-16 text-xl" />
                    <div>
                        <p className="text-lg font-semibold text-slate-900">{user.fullName}</p>
                        <p className="text-sm text-slate-500">{user.username}</p>
                    </div>
                </div>

                <dl className="mt-6 grid gap-4 border-t border-slate-100 pt-6 sm:grid-cols-2">
                    <Info label="Nombre completo">{user.fullName}</Info>
                    <Info label="Usuario">{user.username}</Info>
                </dl>
            </div>

            <div className={cardClass}>
                <h3 className="text-base font-semibold text-slate-900">Tema</h3>
                <p className="mb-4 mt-1 text-sm text-slate-500">
                    Claro, oscuro, o automático para que siga el ajuste de tu ordenador. Se recuerda en este
                    navegador.
                </p>
                <ThemeSegmented />
            </div>

            <div className={cardClass}>
                <h3 className="text-base font-semibold text-slate-900">Sesión</h3>
                <p className="mb-4 mt-1 text-sm text-slate-500">Cierra la sesión en este navegador.</p>
                <button type="button" onClick={logout} className={buttonSecondary}>
                    <LogOut size={16} aria-hidden="true" /> Cerrar sesión
                </button>
            </div>
        </section>
    );
}
