import { useState } from 'react';
import { Droplets, LogIn } from 'lucide-react';
import api from '../api/api';
import { useAuthStore } from '../store/authStore';
import Field from '../components/Field';
import { ThemeQuickToggle } from '../components/ThemeControls';
import { alertClass, buttonPrimary, inputClass } from '../components/uiClasses';

export default function LoginPage() {
    const setUser = useAuthStore((state) => state.setUser);

    const [username, setUsername] = useState('');
    const [password, setPassword] = useState('');
    const [error, setError] = useState(null);
    const [loading, setLoading] = useState(false);

    const handleSubmit = async (event) => {
        event.preventDefault();
        setError(null);
        setLoading(true);

        try {
            const { data } = await api.post('/auth/login', { username, password });
            setUser(data);
        } catch (err) {
            setError(err.response?.status === 401 ? 'Usuario o contraseña incorrectos' : 'No se pudo conectar con el servidor');
        } finally {
            setLoading(false);
        }
    }

    return (
        <div className="relative flex min-h-screen items-center justify-center bg-[linear-gradient(160deg,var(--sidebar-from),var(--sidebar-to))] px-4">
            <div className="absolute right-4 top-4">
                <ThemeQuickToggle />
            </div>

            <form onSubmit={handleSubmit} className="w-full max-w-sm space-y-5 rounded-2xl border border-slate-200 bg-white p-8 shadow-2xl">
                <div className="text-center">
                    <span className="mx-auto inline-flex h-12 w-12 items-center justify-center rounded-2xl bg-[linear-gradient(135deg,#4f46e5,#7c3aed)] text-white shadow-lg shadow-indigo-500/30">
                        <Droplets size={26} aria-hidden="true" />
                    </span>
                    <h1 className="mt-4 text-2xl font-bold text-slate-900">
                        Fontanería <span className="text-blue-600">Xinarro</span>
                    </h1>
                    <p className="mt-1 text-sm text-slate-500">Inicia sesión para continuar</p>
                </div>

                <Field label="Usuario" htmlFor="username">
                    <input
                        id="username"
                        value={username}
                        onChange={(e) => setUsername(e.target.value)}
                        autoComplete="username"
                        autoFocus
                        required
                        className={inputClass}
                    />
                </Field>

                <Field label="Contraseña" htmlFor="password">
                    <input
                        id="password"
                        type="password"
                        value={password}
                        onChange={(e) => setPassword(e.target.value)}
                        autoComplete="current-password"
                        required
                        className={inputClass}
                    />
                </Field>

                {error && <p role="alert" className={alertClass}>{error}</p>}

                <button type="submit" disabled={loading} className={`${buttonPrimary} w-full`}>
                    <LogIn size={18} aria-hidden="true" />
                    {loading ? 'Cargando...' : 'Iniciar sesión'}
                </button>
            </form>
        </div>
    )
}
